package com.codereview.agent.tool;

import com.codereview.framework.context.ReviewScope;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SourceReadTool 路径约束测试。
 */
class SourceReadToolTest {

    /**
     * 相对路径 review.diff 可以读。
     *
     * @param dir 临时工作区
     */
    @Test
    void should_read_relative_review_diff(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("review.diff"), "diff-body", StandardCharsets.UTF_8);
        SourceReadTool tool = new SourceReadTool();
        ReviewScope scope = new ReviewScope(1L, 2L, 3L, "tester", dir);

        String content = tool.readSource("review.diff", scope);

        assertThat(content).isEqualTo("diff-body");
    }

    /**
     * 工作区内的绝对路径也可以读，兼容模型把沙箱绝对路径原样传回。
     *
     * @param dir 临时工作区
     */
    @Test
    void should_read_absolute_path_inside_workspace(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("review.diff");
        Files.writeString(file, "abs-body", StandardCharsets.UTF_8);
        SourceReadTool tool = new SourceReadTool();
        ReviewScope scope = new ReviewScope(1L, 2L, 3L, "tester", dir);

        String content = tool.readSource(file.toAbsolutePath().toString(), scope);

        assertThat(content).isEqualTo("abs-body");
    }

    /**
     * 工作区外的路径拒绝读取。
     *
     * @param dir 临时工作区
     */
    @Test
    void should_reject_path_outside_workspace(@TempDir Path dir) {
        SourceReadTool tool = new SourceReadTool();
        ReviewScope scope = new ReviewScope(1L, 2L, 3L, "tester", dir);

        String content = tool.readSource(dir.getRoot().resolve("outside.txt").toString(), scope);

        assertThat(content).startsWith("非法的文件路径");
    }
}
