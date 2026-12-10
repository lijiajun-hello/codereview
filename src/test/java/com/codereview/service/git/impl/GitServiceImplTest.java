package com.codereview.service.git.impl;

import com.codereview.service.UserGitCredentialService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * GitServiceImpl 提交 diff 拼接测试。
 */
@ExtendWith(MockitoExtension.class)
class GitServiceImplTest {

    @Mock
    private UserGitCredentialService userGitCredentialService;

    @InjectMocks
    private GitServiceImpl gitService;

    /**
     * 只拼接指定 SHA 的 diff，不把后续提交混进去。
     *
     * @param repoDir 临时仓库
     */
    @Test
    void should_only_include_given_commit_diff(@TempDir Path repoDir) throws Exception {
        git(repoDir, "init");
        git(repoDir, "config", "user.email", "test@example.com");
        git(repoDir, "config", "user.name", "tester");
        Files.writeString(repoDir.resolve("a.txt"), "one\n", StandardCharsets.UTF_8);
        git(repoDir, "add", ".");
        git(repoDir, "commit", "-m", "first");
        String firstSha = git(repoDir, "rev-parse", "HEAD").trim();
        Files.writeString(repoDir.resolve("b.txt"), "two\n", StandardCharsets.UTF_8);
        git(repoDir, "add", ".");
        git(repoDir, "commit", "-m", "second");

        String diff = gitService.diffCommits(repoDir, List.of(firstSha));

        assertThat(diff).contains(firstSha).contains("a.txt").doesNotContain("b.txt");
    }

    /**
     * 在临时仓库里执行 git 命令并返回标准输出。
     *
     * @param dir  仓库目录
     * @param args git 参数
     * @return 标准输出
     */
    private String git(Path dir, String... args) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder();
        builder.command().add("git");
        builder.command().add("-C");
        builder.command().add(dir.toString());
        builder.command().addAll(List.of(args));
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int exit = process.waitFor();
        if (exit != 0) {
            throw new IllegalStateException("git failed: " + output);
        }
        return output;
    }
}
