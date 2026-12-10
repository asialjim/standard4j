# standard4j

> 把业务开发中反复出现的**标准**沉淀成代码：行政代码、民族/性别/学历等字典、货币金额、业务异常体系、统一响应体、命名标准。

"标准"指的不是 Java 语言标准库，而是**国标/ISO 这类真正有出处的标准**——凡是能对齐 GB 的都对 GB，能对齐 ISO 的都对齐 ISO，都覆盖不到才自定义编码。

`standard4j` **零第三方依赖**，只依赖 JDK。

---

## 它解决什么问题

| 你本来会这么写 | 问题 |
|---|---|
| `enum Gender { MALE, FEMALE }` | 与国标 `GB/T 2261.1` 的码值对不上，对接政务/银行系统时要写映射层 |
| 每个项目自己定义 `Result<T>` | 字段名、成功码、分页元数据各不相同，前端要为每个后端写适配 |
| `throw new RuntimeException("用户不存在")` | 没有错误码，无法被前端或运维程序化处理 |
| `double price = 19.99` | 浮点误差；货币精度未定义；跨币种运算无保护 |
| 每个实体类自己定 `name`/`gender`/`idCard` 字段类型 | 同一个"性别"在不同实体里类型不同，无法复用校验和脱敏 |

---

## 特性

**统一字典模型（`code`）** — 所有标准代码实现同一个 `Code` 接口，提供 `of` / `ofNullable` / `ofOrDefault` 三口径查找，`CodeView` 结构化视图用于前后端交互

**业务异常体系（`exception`）** — `ResCode` 把"错误码 + HTTP 状态 + 消息"绑在一起；`BusinessException` / `SystemException` 分层；`resCode.thr()` 一行抛出

**统一响应体（`result`）** — `Result<T>` 成功/失败/数据；`PageMeta` 分页元数据

**国际标准字典（`human` / `region` / `i18n` / `money`）** — 性别、婚姻、政治面貌、民族、学历、学位（GB/T 系列）；国家地区 249 项（ISO 3166-1）；语言（ISO 639-1）；货币 179 种（ISO 4217）

**不可变金额（`money`）** — `Money(BigDecimal, Currency)`，禁用浮点，带精度与跨币种保护

**命名标准（`entity`）** — 业务字段以**可组合接口**落实（`Nameable` / `Genderable` / `Certifiable` / `Auditable` 等），字段类型绑定字典枚举

**脱敏规则契约（`sensitive`）** — `MaskRule` 描述"哪一段要遮"，`Masker` 是执行 SPI

**平台与行业契约（`platform` / `industry`）** — 只定义接口，数据谁用谁实现

---

## 安装

```xml
<dependency>
    <groupId>com.asialjim</groupId>
    <artifactId>standard4j</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

**零依赖**——不引入 Jackson、Spring 或任何第三方库。

---

## 快速开始

### 字典：三个查找口径

```java
import com.asialjim.standard4j.human.Gender;

// 严格：找不到抛异常，用于"必须合法"的场景
Gender g = Gender.of("1");

// Optional：调用方自己处理缺失
Optional<Gender> opt = Gender.ofNullable("9");

// 宽容：未匹配返回 UNKNOWN，用于展示和反序列化兜底
Gender d = Gender.ofOrDefault(null);     // → Gender.UNKNOWN
```

每个字典都是这样，不用记不同枚举的不同写法。

### 给前端：输出结构化视图

```java
Gender g = Gender.of("1");

// 只要码值
String code = g.getCode();               // "1"

// 要给人看
String label = g.getLabel();             // "男"

// 前后端交互：结构化视图
CodeView view = g.view();                // CodeView[code=1, label=男, description=男]
```

`CodeView` 让前端能**同时**拿到用于展示的 `label` 和用于回传的 `code`，避免"只传了中文名，回传时对不上"的断链。

### 异常：把错误码和 HTTP 状态绑在一起

```java
import com.asialjim.standard4j.exception.ResCode;
import com.asialjim.standard4j.exception.BusinessException;

public enum UserErrorCode implements ResCode {
    USER_NOT_FOUND("A0201", "用户不存在", 404),
    USER_DISABLED ("A0202", "用户已禁用", 403);

    private final String code;
    private final String label;
    private final int status;

    UserErrorCode(String code, String label, int status) {
        this.code = code;
        this.label = label;
        this.status = status;
    }

    @Override public String getCode()  { return code; }
    @Override public String getLabel() { return label; }
    @Override public int    getStatus(){ return status; }
}

// 抛
throw UserErrorCode.USER_NOT_FOUND.ex();
// 或一行
UserErrorCode.USER_NOT_FOUND.thr();

// 自定义消息
throw UserErrorCode.USER_NOT_FOUND.ex("id=10086 的用户不存在");
```

### 统一响应体

```java
import com.asialjim.standard4j.result.Result;

// 成功
Result<User> ok = Result.ok(user);

// 无数据
Result<Void> empty = Result.ok();

// 失败：自动取 ResCode 的码值与消息
Result<User> fail = Result.fail(UserErrorCode.USER_NOT_FOUND);

// 自定义消息
Result<User> fail2 = Result.fail(UserErrorCode.USER_NOT_FOUND, "该用户已被删除");
```

返回 JSON：

```json
{ "success": true, "status": 200, "code": "0", "message": "OK", "data": { } }
```

### 金额：不用浮点

```java
import com.asialjim.standard4j.money.Money;
import com.asialjim.standard4j.money.Currency;

Money price = Money.of(new BigDecimal("19.99"), Currency.CNY);

// 从最小单位构造（分）
Money fromMinor = Money.ofMinor(1999, Currency.CNY);

// 运算：币种不同直接抛异常
Money total = price.add(Money.of(new BigDecimal("5.01"), Currency.CNY));

// 取最小单位
long minor = total.toMinor();           // 2500
```

### 命名标准：可组合接口

```java
import com.asialjim.standard4j.entity.*;

// 一个"自然人"需要的字段，由接口组合而来
public class NaturalPerson implements Nameable, Genderable, BirthDateable, Certifiable {
    private String name;
    private Gender gender;
    private LocalDate birthDate;
    private Set<Certificate> certificates;

    // getter / setter 由接口约定
}
```

好处是字段语义和类型被固定下来——`Genderable` 的 `gender` 一定是 `Gender` 枚举，不会出现"这个实体用 String 那个用 int"。

---

## 模块

单模块，按包划分：

| 包 | 内容 |
|---|---|
| `code` | `Code` / `HierarchicalCode` / `CodeView` / `CodeRepository` / `AliasTable` / `CodeCodec` |
| `exception` | `ResCode` / `BusinessException` / `SystemException` / `SimpleResCode` |
| `result` | `Result<T>` / `PageMeta` |
| `entity` | `Nameable` / `Genderable` / `Certifiable` / `Auditable` 等 14 个可组合接口 |
| `human` | `Gender` / `MaritalStatus` / `PoliticalAffiliation` / `EthnicGroup` / `Education` / `Degree` / `IdCardType` |
| `region` | `CountryOrRegion`（249 项）+ `AdministrativeDivision` 契约 |
| `i18n` | `Language`（ISO 639-1） |
| `money` | `Currency`（179 种）/ `Money` |
| `sensitive` | `MaskRule` / `Masker` / `Maskable` / `CommonMaskRule` |
| `platform` | `Platform` / `PlatformApplication` + 仓库契约 |
| `industry` | `Industry` + 仓库契约 |
| `log` | `LogCons` |

---

## 设计取向

**数据策略：小字典封闭枚举，大数据集只给契约。**

性别、婚姻状况这类只有几项的，做成枚举内置数据；行政区划、行业分类这类几万条的，只定义接口和仓库契约，**数据谁用谁实现**——库不该背着一个几十 MB 的行政区划表，也不该决定数据什么时候更新。

**对齐优先级：国标 > ISO > 自定义。**

能与 GB 对齐的对 GB，能与 ISO 对齐的对 ISO。这样对接政务、金融、跨境系统时不需要写映射层。

**零依赖。**

不引 Jackson，序列化适配放在 `util4j`；不引 Spring，自动配置放在 `sensitive4j` / `web4j`。本库保持纯 JDK，任何地方都能用。

**未知码值不静默。**

每个字典都有 `UNKNOWN`，但 `of()` 是严格的会抛异常。宽容解析必须显式选 `ofOrDefault()`——不会因为写了个 `of()` 就把脏数据悄悄变成 `UNKNOWN`。

---

## 文档

| 文档 | 内容 |
|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 总体架构、包职责、依赖方向、技术选型 |
| [docs/CODES.md](docs/CODES.md) | 字典体系：三口径查找、层级字典、仓库契约、序列化编解码 |
| [docs/EXCEPTION.md](docs/EXCEPTION.md) | 异常体系与统一响应体 |
| [docs/ENTITY.md](docs/ENTITY.md) | 命名标准：可组合接口的设计与用法 |
| [docs/DICTIONARIES.md](docs/DICTIONARIES.md) | 各字典的标准依据与码值范围 |
| [docs/MONEY.md](docs/MONEY.md) | 货币与金额模型 |
| [docs/SENSITIVE.md](docs/SENSITIVE.md) | 脱敏规则契约 |
| [docs/DESIGN.md](docs/DESIGN.md) | 设计决策与取舍 |

---

## 构建

```bash
mvn test
```

---

## License

Apache License 2.0 — 见 [LICENSE](LICENSE)
