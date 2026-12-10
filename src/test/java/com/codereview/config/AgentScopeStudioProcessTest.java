package com.codereview.config;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Studio 子进程命令解析和探测。
 */
class AgentScopeStudioProcessTest {

    /**
     * 配了 command 就按空白拆开用，不再去 PATH 找 as_studio。
     */
    @Test
    void should_use_configured_command() {
        List<String> cmd = AgentScopeStudioProcess.resolveCommand("D:\\node\\node.exe D:\\studio\\cli.js");

        assertThat(cmd).containsExactly("D:\\node\\node.exe", "D:\\studio\\cli.js");
    }

    /**
     * 包装脚本旁边有 node 和 cli.js 时，直接跑 node，方便退出时杀掉。
     *
     * @param dir 临时 npm 前缀
     */
    @Test
    void should_resolve_node_and_cli_from_wrapper(@TempDir Path dir) throws Exception {
        Path cli = dir.resolve("node_modules").resolve("@agentscope")
                .resolve("studio").resolve("bin").resolve("cli.js");
        Files.createDirectories(cli.getParent());
        Files.writeString(cli, "");
        Path node = dir.resolve(AgentScopeStudioProcess.isWindows() ? "node.exe" : "node");
        Files.writeString(node, "");
        Path wrapper = dir.resolve(AgentScopeStudioProcess.isWindows() ? "as_studio.cmd" : "as_studio");
        Files.writeString(wrapper, "");

        List<String> cmd = AgentScopeStudioProcess.resolveFromWrapper(wrapper);

        assertThat(cmd).containsExactly(node.toAbsolutePath().toString(), cli.toAbsolutePath().toString());
    }

    /**
     * node 在全局前缀的上一级时也能找到，和本机 D:\\node\\node.exe 的布局一致。
     *
     * @param dir 临时根目录
     */
    @Test
    void should_find_node_in_parent_of_prefix(@TempDir Path dir) throws Exception {
        Path prefix = dir.resolve("node_global");
        Path cli = prefix.resolve("node_modules").resolve("@agentscope")
                .resolve("studio").resolve("bin").resolve("cli.js");
        Files.createDirectories(cli.getParent());
        Files.writeString(cli, "");
        Path node = dir.resolve(AgentScopeStudioProcess.isWindows() ? "node.exe" : "node");
        Files.writeString(node, "");
        Path wrapper = prefix.resolve(AgentScopeStudioProcess.isWindows() ? "as_studio.cmd" : "as_studio");
        Files.writeString(wrapper, "");

        List<String> cmd = AgentScopeStudioProcess.resolveFromWrapper(wrapper);

        assertThat(cmd.get(0)).isEqualTo(node.toAbsolutePath().toString());
        assertThat(cmd.get(1)).isEqualTo(cli.toAbsolutePath().toString());
    }

    /**
     * 没有 cli.js 时 Windows 用 cmd.exe 跑包装脚本。
     *
     * @param dir 临时目录
     */
    @Test
    void should_fallback_to_wrapper_when_cli_missing(@TempDir Path dir) throws Exception {
        Path wrapper = dir.resolve("as_studio.cmd");
        Files.writeString(wrapper, "");

        List<String> cmd = AgentScopeStudioProcess.wrapperFallback(wrapper);

        if (AgentScopeStudioProcess.isWindows()) {
            assertThat(cmd).containsExactly("cmd.exe", "/c", wrapper.toAbsolutePath().toString());
        } else {
            assertThat(cmd).containsExactly(wrapper.toAbsolutePath().toString());
        }
    }

    /**
     * 端口上已经有 HTTP 服务时视为 Studio 就绪。
     */
    @Test
    void should_detect_reachable_http() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            exchange.close();
        });
        server.start();
        int port = server.getAddress().getPort();
        try {
            assertThat(AgentScopeStudioProcess.isReachable("http://127.0.0.1:" + port)).isTrue();
        } finally {
            server.stop(0);
        }
    }

    /**
     * 没有进程在听时不能当成 Studio 已启动。
     */
    @Test
    void should_treat_closed_port_as_unreachable() {
        assertThat(AgentScopeStudioProcess.isReachable("http://127.0.0.1:1")).isFalse();
    }

    /**
     * 目标地址已经能访问时不要再拉起进程。
     *
     * @param dir 不会被用到的工作目录
     */
    @Test
    void should_skip_start_when_already_listening(@TempDir Path dir) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            exchange.close();
        });
        server.start();
        int port = server.getAddress().getPort();
        try {
            AgentScopeStudioProcess studio = new AgentScopeStudioProcess();
            boolean ok = studio.ensureRunning(
                    "http://127.0.0.1:" + port,
                    "this-binary-does-not-exist",
                    dir,
                    Duration.ofSeconds(1));
            assertThat(ok).isTrue();
        } finally {
            server.stop(0);
        }
    }
}
