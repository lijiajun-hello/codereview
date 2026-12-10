package com.codereview.controller;

import com.codereview.controller.vo.RepositoryReqVO;
import com.codereview.controller.vo.RepositoryRespVO;
import com.codereview.framework.web.ApiResult;
import com.codereview.service.RepositoryService;
import com.codereview.service.git.CommitInfo;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import jakarta.annotation.Resource;

/**
 * 仓库管理接口。
 */
@RestController
@RequestMapping("/api/repos")
public class RepositoryController {

    /*===================================service start=====================================*/

    @Resource
    private RepositoryService repositoryService;

    /*===================================service end=====================================*/

    /**
     * 登记仓库。
     *
     * @param reqVO 仓库入参
     * @return 仓库 id
     */
    @PostMapping
    public ApiResult<Long> create(@Valid @RequestBody RepositoryReqVO reqVO) {
        return ApiResult.success(repositoryService.create(reqVO));
    }

    /**
     * 仓库列表。
     *
     * @return 仓库列表
     */
    @GetMapping
    public ApiResult<List<RepositoryRespVO>> list() {
        return ApiResult.success(repositoryService.list());
    }

    /**
     * 更新仓库。
     *
     * @param id    仓库 id
     * @param reqVO 仓库入参
     * @return 成功
     */
    @PutMapping("/{id}")
    public ApiResult<Void> update(@PathVariable Long id, @Valid @RequestBody RepositoryReqVO reqVO) {
        repositoryService.update(id, reqVO);
        return ApiResult.success();
    }

    /**
     * 删除仓库。
     *
     * @param id 仓库 id
     * @return 成功
     */
    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable Long id) {
        repositoryService.delete(id);
        return ApiResult.success();
    }

    /**
     * 列出远程分支。
     *
     * @param id 仓库 id
     * @return 分支名列表
     */
    @GetMapping("/{id}/branches")
    public ApiResult<List<String>> listBranches(@PathVariable Long id) {
        return ApiResult.success(repositoryService.listBranches(id));
    }

    /**
     * 预览命中的提交。
     *
     * @param id      仓库 id
     * @param branch  目标分支
     * @param keyword 关键字
     * @return 命中的提交列表
     */
    @GetMapping("/{id}/commits")
    public ApiResult<List<CommitInfo>> previewCommits(@PathVariable Long id,
                                                      @RequestParam String branch,
                                                      @RequestParam String keyword) {
        return ApiResult.success(repositoryService.previewCommits(id, branch, keyword));
    }
}
