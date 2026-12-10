# 依赖注入

业务类用 `@Resource` 字段注入。跟当前类已有的写法，不要改成构造器注入。

`config` 里已经在用 `@RequiredArgsConstructor` + `final` 的配置类不要改回字段注入。新代码如果加在那种类里，继续用构造器注入。

## 业务类

```java
@Component
public class ReviewTaskHelper {

    /*===================================mapper start=====================================*/

    @Resource
    private ReviewTaskMapper reviewTaskMapper;

    /*===================================mapper end=====================================*/

    /*===================================service start=====================================*/

    @Resource
    private ReviewReportService reviewReportService;

    /*===================================service end=====================================*/

    /*===================================other start=====================================*/

    @Resource
    private ReviewTaskProducer reviewTaskProducer;

    /*===================================other end=====================================*/
}
```

用 `@Resource` 注入 bean 时，必须按种类包上分段注释。类里已经有对应段时，新字段放进那段，不要再开一段。

| 注入的是 | 段名 |
|---|---|
| Mapper | `mapper` |
| Service | `service` |
| 其余（MQ、Git、锁、Agent 相关 Bean） | `other` |

```java
/*===================================service start=====================================*/

@Resource
private ReviewReportService reviewReportService;

/*===================================service end=====================================*/
```

`mapper`、`other` 同样是 `/*===================================段名 start=====================================*/` 到对应的 `end`。

## 不要做

- 不要把现有 `@Resource` 批量换成 `@RequiredArgsConstructor`。
- 不要在字段上加 `@Autowired`。
- 测试要替换依赖时，用 Mockito 的 `@InjectMocks`，或者测纯函数时直接 `new`。不要为了好测去改生产代码的注入方式。
