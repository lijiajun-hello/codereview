# 给代理的约定

改这个仓库前先读 `docs/conventions/README.md`，再按里面的索引打开需要的细则。

`.cursor/rules` 里始终生效的是项目边界、Java 可读性、方法注释、MySQL 索引。和用户当次要求冲突时，听用户的。和正在改的类冲突时，跟那个类已有的写法。

密钥在 `src/main/resources/application-local.yml`，这个文件不提交。
