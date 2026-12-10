# standard4j 架构

## 定位

`standard4j` 是**标准库**，不是工具库，也不是框架。

它回答的问题是：**"性别字段应该用什么类型？"**——答案不是一个 `enum Gender`，而是一个**能对齐 GB/T 2261.1 码值、能序列化成前端友好的结构、能被其他库复用的** `enum Gender`。

判断某个东西该不该进 `standard4j`：

- 它是否有**外部标准依据**（国标、ISO、行业规范）？有 → 进。
- 它是否会被**多个项目重复定义**？是 → 进。
- 它是否只是便利方法？不是 → 去 `util4j`。

## 技术选型

| 决策 | 选择 | 理由 |
|---|---|---|
| 依赖 | **零第三方依赖** | 任何项目都能引；序列化/容器适配下沉到下游库 |
| 数据形态 | 小字典枚举，大数据集只给契约 | 库不该背着几十 MB 的行政区划表 |
| 字典接口 | 统一 `Code` + 三口径查找 | 不让人记不同枚举的不同写法 |
| 错误处理 | `ResCode` 绑定码值与 HTTP 状态 | 前端和运维能程序化处理 |
| 金额 | `BigDecimal` + 币种 | 浮点表示金额是 bug，不是风格问题 |
| 实体字段 | 可组合接口（getter/setter） | 不是"标准类"，是"标准字段集" |

## 包结构

```text
com.asialjim.standard4j/
├── code/         字典基础：Code, HierarchicalCode, CodeView, 仓库契约, 编解码 SPI
├── exception/    异常体系：ResCode, BusinessException, SystemException
├── result/       响应体：Result<T>, PageMeta
├── entity/       命名标准：14 个可组合接口 + LifeCycle
├── human/        自然人字典：性别、婚姻、政治面貌、民族、学历、学位、证件类型
├── region/       地域：CountryOrRegion（249 项）、行政区划契约
├── i18n/         语言：ISO 639-1
├── money/        货币与金额：Currency（179 种）、Money
├── sensitive/    脱敏契约：MaskRule, Masker, Maskable
├── platform/     平台契约：Platform, PlatformApplication + 仓库
├── industry/     行业契约：Industry + 仓库
└── log/          日志常量：LogCons
```

## 分层

```text
┌─────────────────────────────────────────────────┐
│  领域字典      human / region / i18n / money     │  ← 具体数据与码值
├─────────────────────────────────────────────────┤
│  契约层        platform / industry / sensitive   │  ← 只有接口，无数数据
├─────────────────────────────────────────────────┤
│  命名标准      entity                            │  ← 可组合字段接口
├─────────────────────────────────────────────────┤
│  基础设施      code / exception / result         │  ← 所有上层都依赖
└─────────────────────────────────────────────────┘
```

越往下越抽象、越稳定。`code` 的 `Code` 接口是整个库的根——`human` 的每个枚举都实现它，`exception` 的 `ResCode` 也继承它。

## 包职责

### `code` — 字典基础设施

```java
public interface Code {
    String getCode();
    String getLabel();
    default String getDescription() { return getLabel(); }
    default boolean isEnabled() { return true; }
    default CodeView view() { return CodeView.of(this); }
}
```

注意方法是 `getCode()` 而不是 `code()`——不能和 `Enum.name()` 的语义混淆，也不能让 Lombok/record 的字段名与方法名打架。

扩展接口：

- `HierarchicalCode` — 带 `parentCode()` 的层级字典（行政区划、行业分类、职业）
- `CodeView` — 结构化输出视图 `(code, label, description)`
- `CodeRepository<T>` — 非枚举字典的查询契约
- `HierarchicalCodeRepository<T>` — 层级字典的仓库契约
- `AliasTable<T>` — 别名映射（同一事物的多种叫法）
- `CodeCodec` — 序列化编解码 SPI

### `exception` — 错误码与异常

核心是 `ResCode` 同时继承 `Code`：

```java
public interface ResCode extends Code {
    int getStatus();                                    // HTTP 状态
    default String getMsg() { return getLabel(); }
    default BusinessException ex() { ... }              // 构造异常
    default void thr() { throw ex(); }                  // 直接抛出
}
```

一个错误码同时是：字典项（`Code`）、HTTP 状态载体、异常工厂。这样"定义错误码"就是一处的事。

### `result` — 统一响应体

```java
public record Result<T>(boolean success, int status, String code, String message, T data)
```

**不含分页字段**。分页是业务语义——有的接口返回 `List`，有的返回 `Page<List>`，由返回类型显式表达，而不是藏在一个 `page` 字段里。

### `entity` — 命名标准

这一包最容易被误解。它不是"标准实体类"，而是**标准字段集的接口**：

```java
public interface Genderable {
    Gender getGender();
    void setGender(Gender gender);
}
```

业务实体按需组合：

```java
class Employee implements Nameable, Genderable, BirthDateable, Certifiable, Auditable { }
```

好处：

- 字段类型被固定——`gender` 一定是 `Gender` 枚举
- 跨模块传递时能按能力声明参数：`void send(Smsable target)` 而不是 `void send(Object target)`
- 校验器、脱敏器能按接口批量处理

### `human` / `region` / `i18n` — 有国标/ISO 依据的字典

每个枚举的码值都能在对应标准里查到。见 [DICTIONARIES.md](DICTIONARIES.md)。

### `money` — 金额

```java
public record Money(BigDecimal amount, Currency currency)
```

不可变 record，运算返回新实例，币种不同直接抛 `MoneyErrorCode`。

### `platform` / `industry` — 纯契约

只有接口和仓库契约，**没有任何数据**。平台码值、行业分类数据由使用方提供。

### `sensitive` — 脱敏契约

`MaskRule` 描述"哪一段要遮"，`Masker` 是执行 SPI。**本库只定义规则**，真正的实现放在 `sensitive4j`。

## 依赖方向

```text
standard4j  ← 零第三方依赖，只依赖 JDK
    ↑
    ├── sensitive4j    （用 ResCode / MaskRule / Code）
    ├── web4j          （用 Result / ResCode）
    ├── cache4j        （用 Code，可选）
    └── util4j         （用 Code 做序列化适配）
```

**没有任何反向依赖。** `standard4j` 不知道 `util4j` 的存在，也不知道 `sensitive4j`。

序列化适配（Jackson 的 `@CodeRef`、`CodeView` 输出）放在 `util4j` 和 `sensitive4j-jackson`，因为那些库已经依赖了 Jackson。`standard4j` 只定义 `CodeCodec` SPI，谁实现谁负责。

## 数据策略

这是理解 `standard4j` 的关键：**不是所有字典都内置数据**。

| 类别 | 策略 | 例子 |
|---|---|---|
| 小封闭字典 | 枚举内置全部数据 | `Gender`（3 项）、`MaritalStatus`（5 项）、`Education`（10 项） |
| 中等封闭字典 | 枚举内置，可能较长 | `Currency`（179 种）、`CountryOrRegion`（249 项） |
| 大数据集 | **只给接口 + 仓库契约** | `AdministrativeDivision`（3000+ 县级）、`Industry`（1000+）、`Occupation`（2000+） |
| 外部定义 | 只给接口 | `Platform` / `PlatformApplication`（码值由需求方定） |

判断依据：数据是否**稳定**且**体量可控**。货币种类变化很慢、249 个国家地区也能接受；行政区划每年调整、行业分类每几年修订、职业分类几千项——这些放进来会让库变成数据包，且使用者无法控制数据版本。

## 未实现的包

以下在早期设计中提到但**当前未实现**：

| 包 | 状态 | 说明 |
|---|---|---|
| `certificate` | 未实现 | 证照类型（GB/T 36901~36904），概念与数据来源待确认 |
| `validate` | 未实现 | 统一校验器（身份证、社会信用代码等） |
| `unit` | 未实现 | 计量单位（GB 3100/3101/3102） |

`IdCardType`（证件类型枚举）已在 `human` 包中实现；`certificate` 是更上层的证照体系，与它不是一回事。
