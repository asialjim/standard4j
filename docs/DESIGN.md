# standard4j 设计决策

记录"为什么这样做"，以及被放弃的替代方案。

---

## D1：为什么叫"标准"库而不是"通用"库

名称决定了收录标准。

`util4j` 收"便利方法"（HMAC 封装、JSON 工具）；`standard4j` 收"有外部标准依据的数据结构与契约"。

判断规则：

> 如果一个东西加进来，我能不能说出**它的码值/字段来自哪个标准**？不能 → 不该进 `standard4j`。

这条规则挡住了很多诱惑：加个 `Result.success()` 的语法糖、加个 `StringUtils.isBlank` 的包装、加个 `DateUtils` —— 都不该进。

---

## D2：为什么指针零第三方依赖

`standard4j` 只依赖 JDK。

代价是放弃了直接用 Jackson 注解做序列化。收益是**任何项目都能引**——包括不用 Jackson 的、用 Gson 的、用 Fastjson 的、以及运行在受限环境（Android、GraalVM native）的。

序列化适配下沉到下游：

- `CodeCodec` SPI 定义在 `standard4j`
- Jackson 实现放在 `util4j` / `sensitive4j-jackson`
- 依赖方向是 `util4j → standard4j`，反过来不成立

**替代方案被否**：直接在 `standard4j` 里用 Jackson 注解。否掉因为它把"标准"和"序列化技术选型"绑死了。

---

## D3：为什么 `Code` 用 `getCode()` 而不是 `code()`

三个原因：

1. **和 `Enum.name()` 混淆**。枚举有 `name()` 返回常量名，如果 `Code` 也有 `code()`，`Gender.MALE.code()` 和 `Gender.MALE.name()` 看起来像一回事，实际完全不同。
2. **record/Lombok 冲突**。record 的访问器是 `code()`，若接口也是 `code()`，record 实现 `Code` 时会意外"免费"满足契约——但语义可能不对。
3. **JavaBean 一致性**。既然有 `getLabel()`、`getDescription()`，`getCode()` 才是一套。

---

## D4：为什么要三个查找口径而不是一个

```java
Gender.of("1");              // 严格，未匹配抛异常
Gender.ofNullable("1");      // 返回 Optional
Gender.ofOrDefault("1");     // 返回 UNKNOWN
```

**只给一个会怎样**：

- 只给 `of()` 且宽容 → 脏数据静默变 `UNKNOWN`，bug 到下游才暴露
- 只给 `of()` 且严格 → 展示层、反序列化层到处要写 try-catch
- 只给 `ofNullable()` → 每个调用点都要写 `.orElseThrow()` 或 `.orElse()`

三个口径覆盖三类真实场景，且**宽容必须显式选择**。这是关键——`ofOrDefault` 的名字足够长，写的时候会停下来想一下。

---

## D5：为什么 `UNKNOWN` 的码值有时是 `"-"`

有的字典标准里有"未知"的码值，有的没有：

| 字典 | UNKNOWN 码值 | 来源 |
|---|---|---|
| `Gender` | `"0"` | GB/T 2261.1 定义了 `0` = 未知性别 |
| `MaritalStatus` | `"0"` | GB/T 2261.2 定义了 `0` = 未知 |
| `CountryOrRegion` | `"-"` | ISO 3166-1 没有"未知国家" |
| `CommonMaskRule` | `"-"` | 自定义规则，无标准 |

**规则：标准有定义就用标准的，没有才用 `"-"`。**

不用 `null` 作为 UNKNOWN 的码值，因为数据库列可能 `NOT NULL`，且 `null` 与"字段缺失"无法区分。

---

## D6：为什么响应体不加分页字段

早期版本 `Result<T>` 有 `T data` + `PageMeta page`。后来删了。

**问题**：

```java
Result<User>  single = ...;   // page 字段永远是 null
Result<List<User>> list = ...; // page 有值
```

同一类型带两种语义，导致：

- 前端要判断 `page != null` 才知道有没有分页
- 单条查询的 JSON 里混进无用字段
- 深层嵌套（`Result<Page<Result<User>>>`）时语义混乱

**现在**：`PageMeta` 独立定义，业务侧自己组合返回类型：

```java
record Page<T>(List<T> items, PageMeta meta) { }
```

"这个接口有没有分页"从**返回类型**就能看出来，不用看 JSON。

---

## D7：为什么大数据集只给契约

行政区划 3000+、行业分类 1000+、职业分类 2000+。

内置进库意味着：

| 问题 | 影响 |
|---|---|
| jar 体积 | 增加几 MB |
| 数据版本 | 被锁在库的版本里 |
| 更新节奏 | 每次区划调整都要发版 |
| 数据来源 | 库作者替使用者选了数据源 |

**替代方案被否**：内置数据 + 允许覆盖。否掉因为"覆盖"的语义很难定义——是全量替换还是增量合并？冲突怎么办？最终还是要给契约，不如一开始就只给契约。

数据来源有三条常见路径（国家统计局、民政部公告、第三方 JSON），使用方自己选、自己决定更新节奏。

---

## D8：为什么不提供实体基类

`entity` 包全是接口，没有 `AbstractEntity`。

**基类的问题**：

1. **单继承**。`Employee` 想同时是"人"和"组织成员"，基类做不到。
2. **字段污染**。继承 `BasePerson` 就带上了 `certificateNo`，即使这个实体不需要。
3. **类型锁定**。基类把 `gender` 定义成 `String`，所有子类都是 `String`，改不动。

**接口的问题**：没有默认实现，每个实体要自己写 getter/setter。

**选了接口**，因为实体类通常会继承 ORM 框架的基类（MyBatis-Plus 的 `BaseEntity`、JPA 的 `@MappedSuperclass`），Java 已经不能多继承了。

---

## D9：为什么 `Certifiable` 是六个字段一起

```java
public interface Certifiable {
    IdCardType getCertificateType();
    String getCertificateNo();
    String getCertificateName();
    String getCertificateIssuer();
    LocalDate getCertificateValidFrom();
    LocalDate getCertificateValidTo();
}
```

不做成 `CertificateNoable` / `CertificateTypeable` 分开的细粒度接口。

**理由**：证件必须成套出现。只有号码不知道是什么证件（身份证号 18 位、护照号 9 位、军官证格式又不同），校验和解密都无从下手。

六个字段绑定在一起，`Certifiable` 才有意义。

---

## D10：为什么 `LifeCycle` 是泛型

```java
public interface LifeCycle<S extends Code> {
    S getState();
    void setState(S state);
}
```

订单状态、审批状态、任务状态各不相同，不可能有一个统一的 `State` 枚举。

用 `S extends Code` 约束成字典，既保证了状态是标准化的码值，又不锁定具体枚举。

---

## D11：为什么金额不做除法和汇率

`Money` 有 `add`、`subtract`、`compareTo`，**没有** `divide`、`multiply`、`convertTo`。

**除法的问题**：`100 / 3 = 33.333...`，怎么舍入是业务决策（财务用 `HALF_UP`、统计可能用 `DOWN`、分摊要求"余数给最后一个人"）。库替调用方选一个就是错的。

**汇率的问题**：汇率有时间点、来源（央行中间价 / 银行牌价 / 市场价）、精度。库不该假设。

强制调用方在这些地方停下来写业务逻辑，是故意的摩擦。

---

## D12：为什么 `Currency` 内置 179 项而 `AdministrativeDivision` 不内置

看起来矛盾：一个是 179 项内置，一个是 3000+ 不内置。

判断标准是**变化频率**，不是项数：

| | ISO 4217 货币 | GB/T 2260 行政区划 |
|---|---|---|
| 项数 | 179 | 3000+ |
| 变化频率 | 几年一次（新增币种极少） | **每年**（撤县设区、合并） |
| 数据稳定性 | 高 | 低 |

`CountryOrRegion` 249 项内置也是同样理由——ISO 3166-1 调整极少。

**结论**：项数不是决定因素，变化频率才是。

---

## D13：为什么 `Industry` 只有契约

GB/T 4754 每 5~10 年修订一次（2011 → 2017 → 后续）。相比行政区划（每年），频率低得多。

但仍有 1000+ 项，且修订时会有大范围码值调整。内置意味着一次修订就要发个新版本，使用者还必须跟进。

**现状**：给契约，数据由使用方提供。如果将来有稳定、权威、机器可读的数据源，可以考虑内置。

---

## D14：为什么没实现 `validate` 包

早期设计里有 `validate` 包，提供统一的校验器接口（身份证号、统一社会信用代码、社会信用代码、E.164 手机号、银行卡号等）。

**未实现的原因**：`sensitive4j` 迭代时把身份证、银行卡的**格式校验**和**脱敏**一起做了（因为两者都要解析同样的结构）。校验逻辑放在脱敏库里比单独开一个 `validate` 包更内聚。

如果将来有独立的校验需求（不涉及脱敏），可以再拆出来。

---

## D15：为什么没实现 `certificate` 包

证照类型（GB/T 36901~36904 电子证照系列）比 `IdCardType` 复杂得多：

- 目录代码体系（几百项）
- 证照标识用 OID 形式（`1.2.156.3005.2.x`）
- 发证机构、有效期等元数据

**未实现的原因**：数据来源和范围需要需求方确认。国标只给了编码规则，实际证照目录得从政务系统拿。

`IdCardType` 已经在 `human` 包实现，覆盖了"自然人持有什么证件"这个场景。`certificate` 是更上层的"电子证照体系"，与它不是一回事。

---

## 相关文档

- [ARCHITECTURE.md](ARCHITECTURE.md) — 总体架构与数据策略
- [CODES.md](CODES.md) — 三口径查找的细节
- [DICTIONARIES.md](DICTIONARIES.md) — 各字典的数据量与标准依据
