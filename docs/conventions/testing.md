# 测试规范

新功能要有测试。核心分支（正常、边界、失败）都要覆盖到。80% 是目标；JaCoCo 还没接上时，把测试跑通并说明没做覆盖率检查，不要为了数字补空测试。

先看同目录现有测试用的是哪套，新测试跟着写。

## 一、目录结构

测试类与生产类同包，放在 `src/test/java` 下：

```
src/main/java/com/codereview/service/impl/ReviewTaskServiceImpl.java
src/test/java/com/codereview/service/impl/ReviewTaskServiceImplTest.java
```

## 二、命名规范

- 测试类：`{ClassName}Test`
- 测试方法：`should_{预期行为}_when_{前置条件}` 或 `should_{预期行为}`

```java
class ReviewTaskServiceImplTest {

    @Test
    void should_create_task_when_keyword_present() {
        // given
        // when
        // then
    }

    @Test
    void should_reject_when_branch_blank() {
        // given
        // when & then
    }
}
```

## 三、测试框架

| 场景 | 写法 |
|------|------|
| 默认 | JUnit 5 + `@SpringBootTest`，连接 `application-local.yml` 里的 MySQL、Redis、RabbitMQ |
| 不需要 Spring 的纯函数（关键字匹配、diff 截断、路径排除） | 直接 `new` 被测对象，不要拉 `@SpringBootTest` |
| 用户明确说不要连接数据库、Redis 或 MQ | 才用 Mockito 替换对应依赖 |
| 断言 | 跟同文件已有断言。新文件用 AssertJ `assertThat` |

这个仓库只有一套业务库。会改数据的用例自己准备数据，断言里写清依赖的表和单号，结束时删掉自己插入的行。不要清空整表。

## 四、用户要求不连接时的 Mock 示例

只有用户明确说不要连接数据库、Redis 或 MQ 时才用下面这种写法。没说的时候不要 Mock。

```java
@ExtendWith(MockitoExtension.class)
class ReviewTaskServiceImplTest {

    @Mock
    private ReviewTaskMapper reviewTaskMapper;

    @InjectMocks
    private ReviewTaskServiceImpl reviewTaskService;

    @Test
    void should_insert_task_when_req_valid() {
        // given
        when(reviewTaskMapper.insert(any(ReviewTaskDO.class))).thenReturn(1);

        // when
        reviewTaskService.create(1L, reqVO);

        // then
        verify(reviewTaskMapper, times(1)).insert(any(ReviewTaskDO.class));
    }
}
```

## 五、覆盖率

JaCoCo 接上之后，行覆盖率门槛 80%：

```bash
mvn test jacoco:report jacoco:check
```

重点看 Service 的业务分支、Mapper 自定义 SQL、Convert。

## 检测命令

```bash
mvn test
```
