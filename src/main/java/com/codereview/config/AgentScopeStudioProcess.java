package com.codereview.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 在本机拉起 AgentScope Studio（as_studio）子进程。
 * 目标地址已经在听则复用，不重复启动；只有本类拉起的进程会在应用退出时关掉。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "agentscope.studio.enabled", havingValue = "true")
public class AgentScopeStudioProcess {

    /** 探测 Studio 是否起来时的连接超时 */
    private static final Duration PROBE_TIMEOUT = Duration.ofSeconds(2);

    /** 两次探测之间的间隔 */
    private static final long PROBE_INTERVAL_MS = 500L;

    /** 探测用的短超时客户端，不走业务 RestTemplate */
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(PROBE_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /** Studio 地址，例如 http://localhost:3000 */
    @Value("${agentscope.studio.url:http://localhost:3000}")
    private String studioUrl;

    /** 自定义启动命令；空则自动找 as_studio */
    @Value("${agentscope.studio.command:}")
    private String command;

    /** Studio 工作目录，库文件和日志放这里 */
    @Value("${agentscope.studio.work-dir:data/studio}")
    private String workDir;

    /** 等待 Studio 监听的最长时间 */
    @Value("${agentscope.studio.startup-timeout:60s}")
    private Duration startupTimeout;

    /** 由本类拉起的进程；已有 Studio 在跑时为 null */
    private Process process;

    /** 为 true 时应用退出要杀掉 process */
    private boolean startedByUs;

    /**
     * 按配置确保 Studio 可访问。已在监听则跳过启动。
     *
     * @return 目标地址已经能访问
     */
    public boolean ensureRunning() {
        Duration timeout = startupTimeout == null ? Duration.ofSeconds(60) : startupTimeout;
        return ensureRunning(studioUrl, command, Path.of(workDir), timeout);
    }

    /**
     * 确保 url 可访问：先探测，没有进程再按 command 拉起并等待。
     *
     * @param url       Studio 根地址
     * @param configured 自定义命令，可空
     * @param dir       工作目录
     * @param timeout   等待监听的最长时间
     * @return 等待结束时 url 可访问
     */
    boolean ensureRunning(String url, String configured, Path dir, Duration timeout) {
        // 已经有人占用配置端口，直接复用，避免再起一份
        if (isReachable(url)) {
            log.info("AgentScope Studio already listening, url={}", url);
            return true;
        }

        List<String> cmd = resolveCommand(configured);
        if (cmd == null || cmd.isEmpty()) {
            log.warn("as_studio not found on PATH, skip auto-start");
            return false;
        }

        if (!startProcess(cmd, dir)) {
            return false;
        }
        return waitUntilReachable(url, timeout);
    }

    /**
     * 关掉本类拉起的 Studio。别人先开着的进程不动。
     */
    public void stop() {
        if (!startedByUs || process == null) {
            return;
        }
        long pid = process.pid();
        log.info("stopping AgentScope Studio process, pid={}", pid);
        process.destroy();
        boolean exited = waitForExit(5);
        if (!exited) {
            // 正常结束没赶上，强制杀掉
            process.destroyForcibly();
            waitForExit(3);
        }
        if (isWindows() && process.isAlive()) {
            killWindowsTree(pid);
        }
        startedByUs = false;
        process = null;
    }

    /**
     * 解析启动命令。配了 command 用配置，否则找 as_studio 包装脚本再定位 node 和 cli.js。
     *
     * @param configured 用户配置，可空
     * @return 进程参数；找不到时为 null
     */
    static List<String> resolveCommand(String configured) {
        if (configured != null && !configured.isBlank()) {
            return splitCommand(configured);
        }
        String wrapperName = isWindows() ? "as_studio.cmd" : "as_studio";
        Path wrapper = findOnPath(wrapperName);
        if (wrapper != null) {
            return resolveFromWrapper(wrapper);
        }
        String npxName = isWindows() ? "npx.cmd" : "npx";
        Path npx = findOnPath(npxName);
        if (npx == null) {
            return null;
        }
        if (isWindows()) {
            return List.of("cmd.exe", "/c", npx.toAbsolutePath().toString(), "as_studio");
        }
        return List.of(npx.toAbsolutePath().toString(), "as_studio");
    }

    /**
     * 根据 as_studio 包装脚本定位 node 和 cli.js，方便退出时能杀掉真正的 node 进程。
     *
     * @param wrapper as_studio 或 as_studio.cmd 的路径
     * @return 进程参数
     */
    static List<String> resolveFromWrapper(Path wrapper) {
        Path prefix = wrapper.getParent();
        Path cli = prefix.resolve("node_modules").resolve("@agentscope")
                .resolve("studio").resolve("bin").resolve("cli.js");
        if (!Files.isRegularFile(cli)) {
            return wrapperFallback(wrapper);
        }
        Path node = findNodeNear(prefix);
        if (node == null) {
            return wrapperFallback(wrapper);
        }
        List<String> cmd = new ArrayList<>();
        cmd.add(node.toAbsolutePath().toString());
        cmd.add(cli.toAbsolutePath().toString());
        return cmd;
    }

    /**
     * 判断 url 是否已经有 HTTP 服务。连不上或 5xx 视为未就绪。
     *
     * @param url Studio 根地址
     * @return 可以访问
     */
    static boolean isReachable(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(PROBE_TIMEOUT)
                    .GET()
                    .build();
            HttpResponse<Void> response = HTTP.send(request, HttpResponse.BodyHandlers.discarding());
            return response.statusCode() < 500;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 启动 as_studio，标准输出写到工作目录下的 studio.log。
     *
     * @param cmd 进程参数
     * @param dir 工作目录
     * @return 进程已经拉起
     */
    private boolean startProcess(List<String> cmd, Path dir) {
        try {
            Files.createDirectories(dir);
            Path logFile = dir.resolve("studio.log");
            ProcessBuilder builder = new ProcessBuilder(cmd);
            builder.directory(dir.toFile());
            builder.redirectErrorStream(true);
            builder.redirectOutput(logFile.toFile());
            builder.redirectInput(ProcessBuilder.Redirect.PIPE);
            log.info("starting AgentScope Studio, command={}, workDir={}", cmd, dir);
            process = builder.start();
            process.getOutputStream().close();
            startedByUs = true;
            return true;
        } catch (IOException e) {
            log.warn("start AgentScope Studio failed, command={}", cmd, e);
            startedByUs = false;
            process = null;
            return false;
        }
    }

    /**
     * 轮询直到 url 可访问，或超时、子进程退出。
     *
     * @param url     Studio 根地址
     * @param timeout 最长等待
     * @return 期间变为可访问
     */
    private boolean waitUntilReachable(String url, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (process != null && !process.isAlive()) {
                log.warn("AgentScope Studio process exited before listen, url={}", url);
                startedByUs = false;
                return false;
            }
            if (isReachable(url)) {
                log.info("AgentScope Studio is listening, url={}", url);
                return true;
            }
            sleepQuietly(PROBE_INTERVAL_MS);
        }
        log.warn("AgentScope Studio did not listen in time, url={}, timeout={}", url, timeout);
        return false;
    }

    /**
     * 按空白拆用户配置的命令。
     *
     * @param command 一整行命令
     * @return 参数列表
     */
    static List<String> splitCommand(String command) {
        String[] parts = command.trim().split("\\s+");
        List<String> list = new ArrayList<>();
        for (String part : parts) {
            if (!part.isBlank()) {
                list.add(part);
            }
        }
        return list;
    }

    /**
     * 在 PATH 里找可执行文件。
     *
     * @param name 文件名，例如 as_studio.cmd
     * @return 找到的路径；没有则为 null
     */
    static Path findOnPath(String name) {
        String path = System.getenv("PATH");
        if (path == null || path.isBlank()) {
            return null;
        }
        String[] dirs = path.split(File.pathSeparator);
        for (String dir : dirs) {
            if (dir == null || dir.isBlank()) {
                continue;
            }
            Path candidate = Path.of(dir.trim()).resolve(name);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * 包装脚本附近或 PATH 上的 node。
     *
     * @param prefix npm 全局前缀目录
     * @return node 可执行文件；找不到则为 null
     */
    static Path findNodeNear(Path prefix) {
        String nodeName = isWindows() ? "node.exe" : "node";
        Path inPrefix = prefix.resolve(nodeName);
        if (Files.isRegularFile(inPrefix)) {
            return inPrefix;
        }
        Path parent = prefix.getParent();
        if (parent != null) {
            Path beside = parent.resolve(nodeName);
            if (Files.isRegularFile(beside)) {
                return beside;
            }
        }
        return findOnPath(nodeName);
    }

    /**
     * 找不到 cli.js 时退回包装脚本本身。Windows 必须经 cmd.exe 跑 .cmd。
     *
     * @param wrapper 包装脚本
     * @return 进程参数
     */
    static List<String> wrapperFallback(Path wrapper) {
        String absolute = wrapper.toAbsolutePath().toString();
        if (isWindows()) {
            return List.of("cmd.exe", "/c", absolute);
        }
        return List.of(absolute);
    }

    /**
     * 当前是否 Windows。用来选 .cmd / node.exe。
     *
     * @return Windows 为 true
     */
    static boolean isWindows() {
        String os = System.getProperty("os.name");
        return os != null && os.toLowerCase().contains("win");
    }

    /**
     * 等待子进程退出，中断时恢复中断标记。
     *
     * @param seconds 等待秒数
     * @return 已退出
     */
    private boolean waitForExit(int seconds) {
        try {
            return process.waitFor(seconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return !process.isAlive();
        }
    }

    /**
     * Windows 上按进程树杀掉 cmd 拉起的 node 孙进程。
     *
     * @param pid 根进程 id
     */
    private void killWindowsTree(long pid) {
        try {
            new ProcessBuilder("taskkill", "/T", "/F", "/PID", String.valueOf(pid))
                    .redirectErrorStream(true)
                    .start();
        } catch (IOException e) {
            log.warn("taskkill AgentScope Studio failed, pid={}", pid, e);
        }
    }

    /**
     * 探测间隔睡眠，被中断则退出等待。
     *
     * @param millis 毫秒
     */
    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
