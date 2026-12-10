# 方法长度

可读性优先。同一段业务能顺着读完，就留在一个方法里。

## 和 checkstyle 的关系

`config/checkstyle/checkstyle.xml` 里 `MethodLength` 是 50 行（空行不计）。这和「不要为了 50 行硬拆」是冲突的。

- 写代码时按能读懂来，不要预先拆碎。
- 用户要求跑 `mvn checkstyle:check` 并且它因为这个规则失败时，再拆。
- 拆的时候按职责切开（校验、组装、落库）。不要为了变短改成策略模式，也不要把业务分支塞进 `stream`。

## 适合拆

- 方法里已经有两件互不依赖的事，例如「拉 diff」和「调用 Agent」。
- 同一段逻辑被两个以上入口调用。

## 不要这样拆

- 只为少 10 行，把私有步骤挪到另一个类的 static 方法，调用处变成一串转发。
- 用 `switch` 加策略工厂替换本来就清楚的三五个分支。
- 为了压行数删掉 JavaDoc 或步骤注释。

## 检测

```bash
mvn checkstyle:check
```

失败时先看是 `MethodLength` 还是 `System.out` / `printStackTrace`，再按上面的规则改。
