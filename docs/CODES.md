# 字典体系（`code`）

`code` 包是整个 `standard4j` 的根。所有具体字典（性别、婚姻、货币、国家地区……）都实现同一个 `Code` 接口，因此对外是**统一的查询与序列化口径**。

---

## 核心接口

```java
public interface Code {
    String getCode();                          // 编码，存库用
    String getLabel();                          // 展示名，给人看
    default String getDescription() { return getLabel(); }
    default boolean isEnabled() { return true; }
    default CodeView view() { return CodeView.of(this); }
}
```

**为什么是 `getCode()` 而不是 `code()`**：record 的访问器和 `Code` 的方法同名会让 Lombok/record 生成困难，且 `code()` 与 `Enum.name()` 的语义容易混淆。统一用 JavaBean 风格。

---

## 三个查找口径

每个字典都提供三组方法，语义严格分开：

| 方法 | 未匹配时 | 用在哪 |
|---|---|---|
| `of(code)` | **抛异常** | 必须合法的场景（业务逻辑入口） |
| `ofNullable(code)` | 返回 `Optional.empty()` | 调用方自己决定怎么处理 |
| `ofOrDefault(code)` | 返回 `UNKNOWN` | 展示、反序列化兜底 |

```java
Gender.of("1");                    // → Gender.MALE
Gender.of("99");                   // → 抛 CodeErrorCode.CODE_NOT_FOUND
Gender.ofNullable("99");           // → Optional.empty()
Gender.ofOrDefault("99");          // → Gender.UNKNOWN
```

**为什么不做成默认宽容**：静默把脏数据变成 `UNKNOWN` 会让上游的 bug 到下游才暴露。必须**显式选择**宽容。

每个枚举还有 `unknown()` 静态访问器，方便判断：

```java
if (g == Gender.unknown()) { ... }
```

---

## `UNKNOWN` 的码值

每个封闭字典**必须包含** `UNKNOWN` 项。码值来源：

- 标准里有定义 → 用标准的（性别 `GB/T 2261.1` 的 `0=未知`、`9=未说明`）
- 标准没定义 → 统一用 `"-"`

这样序列化往返幂等：`UNKNOWN` 序列化成 `"-"`，反序列化 `"-"` 又得到 `UNKNOWN`。

---

## 结构性输出：`CodeView`

```java
public record CodeView(String code, String label, String description) {
    public static CodeView of(Code code) { ... }
}
```

**问题**：给前端返回字典字段时有三种常见做法，各有缺陷：

| 做法 | 缺陷 |
|---|---|
| 只返回 `"1"` | 前端要自己维护码值→名称映射，标准变更就断链 |
| 只返回 `"男"` | 前端回传时不知道 `"男"` 对应哪个码，且多语言无解 |
| 返回 `{code, label}` | 还行，但字段名各项目不一样 |

`CodeView` 固定了结构：

```json
{ "code": "1", "label": "男", "description": "男" }
```

前端用 `label` 展示、用 `code` 回传。

---

## 序列化三层口径

这是 `standard4j` 定义的约定，实现分散在下游库：

| 口径 | 形态 | 谁实现 |
|---|---|---|
| **存储（DB）** | 只存 `getCode()` 字符串 | TypeHandler、业务代码 |
| **展示（响应报文）** | `CodeView` 结构 | Jackson 适配（在 `util4j` / `sensitive4j-jackson`） |
| **回传（请求报文）** | 兼容字符串与对象两种 | 同上 |

回传兼容双形态：

```json
"gender": "1"                              → 按 code 解析
"gender": { "code": "1", "label": "男" }   → 取 code 成员解析
```

两者都走 `ofOrDefault` 宽容兜底——未知码变 `UNKNOWN`，不抛异常。**序列化层永远宽容，强校验由业务点显式调 `of()`。**

`CodeCodec` 是这个约定的 SPI 接口，本库只定义默认实现，具体适配由下游完成：

```java
public interface CodeCodec {
    default String encode(Code code) {
        return code == null ? null : code.getCode();
    }
    default <T extends Code> Optional<T> decode(String code, T[] values) {
        return Codes.ofNullable(values, code);
    }
}
```

存储口径（只存 `getCode()`）直接用默认实现即可；展示口径（`CodeView`）需要下游库重写。

Jackson 的 `@CodeRef` 注解声明"此字段按 `CodeView` 输出还是按存储口径输出"，实现在 `util4j`——因为依赖方向是 `util4j → standard4j`。

---

## 层级字典：`HierarchicalCode`

行政区划、行业分类、职业分类都是树形：

```java
public interface HierarchicalCode extends Code {
    int level();                     // 层级深度，顶级从 1 或 0 开始由各字典定义
    String parentCode();             // 上级编码，顶级返回 null
}
```

层级查询（取父节点、取子节点）不在接口里——那需要数据。由 `HierarchicalCodeRepository` 提供：

```java
public interface HierarchicalCodeRepository<T extends HierarchicalCode>
        extends CodeRepository<T> {

    default Optional<T> parentOf(String code) { ... }     // 沿 parentCode() 上溯一层
    List<T> childrenOf(String parentCode);                 // 直接子节点
}
```

`parentOf` 有默认实现（`ofNullable(code).flatMap(item -> ofNullable(item.parentCode()))`），实现方只需要提供 `childrenOf`。

---

## 非枚举字典：仓库契约

行政区划有 3000+ 条，职业有 2000+ 条——不可能做成枚举。这类字典由仓库契约约束成**和枚举一样的查询口径**：

```java
public interface CodeRepository<T extends Code> {
    T unknown();                              // 该字典的 UNKNOWN 项
    Optional<T> ofNullable(String code);      // 唯一必须实现的方法

    default T of(String code)          { ... }  // 未匹配抛 BusinessException
    default T ofOrDefault(String code) { ... }  // 未匹配返回 unknown()
}
```

**只需要实现 `unknown()` 和 `ofNullable()` 两个方法**，`of` / `ofOrDefault` 是默认实现，直接复用。

这样对调用方无感：

```java
Gender.of("1");                             // 枚举：静态方法
industryRepo.of("C39");                     // 仓库：实例方法
industryRepo.ofOrDefault("CXX");            // 同名同语义
```

### 数据从哪来

`standard4j` **不内置**这些数据。使用方自己提供：

```java
// 文件驱动
public class JsonIndustryRepository implements IndustryRepository {
    private final Map<String, Industry> byCode;

    public JsonIndustryRepository(Path jsonFile) {
        // 读 JSON，构建索引
    }
    // ...
}
```

### 别名表

同一事物常有多种叫法（"中国" / "中华人民共和国" / "China"）。`AliasTable` 是映射契约：

```java
public interface AliasTable<T extends Code> {
    String namespace();                                  // 别名空间名，用于日志与错误消息
    Optional<T> ofNullable(String alias);

    default T of(String alias) { ... }                   // 未匹配抛异常
    default T ofOrDefault(String alias, T unknown) { ... }  // 未匹配返回给定兜底值
}
```

**别名解析顺序**：先查正式码值，再查别名表。这样正式码值永远优先，别名冲突时不会覆盖。

---

## 工具类 `Codes`

枚举字典的三口径查找有统一实现，不用每个枚举重复写：

```java
public abstract class Codes {
    public static <T extends Code> T of(T[] values, String code) { ... }
    public static <T extends Code> Optional<T> ofNullable(T[] values, String code) { ... }
}
```

本库的 `Gender` 就是这么写的：

```java
public enum Gender implements Code {
    UNKNOWN ("0", "未知性别"),
    MALE    ("1", "男"),
    FEMALE  ("2", "女"),
    UNSTATED("9", "未说明");

    private final String code;
    private final String label;

    @Override public String getCode()  { return code; }
    @Override public String getLabel() { return label; }

    public static Gender unknown() { return UNKNOWN; }

    public static Gender of(String code) {
        return Codes.of(values(), code);
    }
    public static Optional<Gender> ofNullable(String code) {
        return Codes.ofNullable(values(), code);
    }
    public static Gender ofOrDefault(String code) {
        return ofNullable(code).orElse(UNKNOWN);
    }
}
```

注意 `UNKNOWN("0", "未知性别")`——`GB/T 2261.1` 里 `0` 就是"未知性别"，`9` 是"未说明"。有标准依据时用标准的码值，不要自造。

`Codes` 内部做的三件事：`null` 检查、`trim()`、大小写不敏感匹配。手写容易漏掉其中一两个。

---

## 示例：定义一个自己的字典

```java
public enum Severity implements Code {
    TRACE("T", "提示", true),
    INFO ("I", "信息", true),
    WARN ("W", "警告", true),
    ERROR("E", "错误", true),
    UNKNOWN("-", "未知", true);          // 必须有

    private final String code;
    private final String label;
    private final boolean enabled;

    Severity(String code, String label, boolean enabled) {
        this.code = code;
        this.label = label;
        this.enabled = enabled;
    }

    @Override public String getCode()    { return code; }
    @Override public String getLabel()   { return label; }
    @Override public boolean isEnabled() { return enabled; }

    private static final Map<String, Severity> BY_CODE =
        Arrays.stream(values()).collect(Collectors.toMap(
            s -> s.code.toLowerCase(Locale.ROOT), s -> s));

    public static Severity of(String code) {
        if (code == null) throw CodeErrorCode.CODE_NOT_FOUND.ex();
        Severity s = BY_CODE.get(code.toLowerCase(Locale.ROOT));
        if (s == null) throw CodeErrorCode.CODE_NOT_FOUND.ex(code);
        return s;
    }

    public static Optional<Severity> ofNullable(String code) {
        return Optional.ofNullable(BY_CODE.get(
            code == null ? null : code.toLowerCase(Locale.ROOT)));
    }

    public static Severity ofOrDefault(String code) {
        return ofNullable(code).orElse(UNKNOWN);
    }

    public static Severity unknown() { return UNKNOWN; }
}
```

**查找不区分大小写**——这是 `standard4j` 所有字典的统一约定。构造 `BY_CODE` 时统一转小写。

---

## 相关文档

- [ARCHITECTURE.md](ARCHITECTURE.md) — 包职责与依赖方向
- [DICTIONARIES.md](DICTIONARIES.md) — 各字典的标准依据
- [DESIGN.md](DESIGN.md) — 为什么这样设计
