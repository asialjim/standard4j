# 字典清单与标准依据

每个字典的码值都能在下面列出的标准里查到。**没有标准依据的项不会出现在枚举里**——需要自定义码值时走仓库契约或 `UNKNOWN`。

---

## 自然人（`human`）

| 枚举 | 项数 | 标准 | 说明 |
|---|---|---|---|
| `Gender` | 4 | **GB/T 2261.1** | `0` 未知性别、`1` 男、`2` 女、`9` 未说明 |
| `MaritalStatus` | 8 | **GB/T 2261.2** | 未婚、已婚、丧偶、离婚、未说明等 |
| `PoliticalAffiliation` | 14 | **GB/T 4762** | 中共党员、共青团员、群众、民主党派等 |
| `EthnicGroup` | 120 | **GB/T 3304** | 56 个民族 + 待识别 + 外国血统等 |
| `Education` | 42 | **GB/T 4658** | 研究生、本科、大专、中专、高中及以下各细分 |
| `Degree` | 57 | **GB/T 6864** | 学士、硕士、博士及各学科门类细分 |
| `IdCardType` | 15 | **GA/T 2000.156-2016** | 身份证、护照、港澳台通行证、军官证等 |

### `IdCardType` 的双重身份

```java
public enum IdCardType implements Code, MaskRule {
```

它同时实现 `Code`（字典）和 `MaskRule`（脱敏规则）——因为每种证件类型天然知道"哪几位要遮"。

```java
IdCardType.ID_CARD.mask("110101199001011234");    // 110101********1234
```

这是 `standard4j` 里唯一直接携带脱敏规则的枚举。见 [SENSITIVE.md](SENSITIVE.md)。

### 民族 120 项怎么来的

`GB/T 3304` 定义的不只是 56 个民族，还包括：

- `01` 蒙古族 … `56` 珞巴族（56 个法定民族）
- 待识别民族（如 `97` 其他、`98` 外国血统中国籍人士）
- 各历史时期的合并项

全部保留，因为对接政务/统计系统时对方可能返回任意一项。

---

## 地域（`region`）

| 实体 | 项数 | 标准 |
|---|---|---|
| `CountryOrRegion` | **250**（含 UNKNOWN） | **ISO 3166-1** |
| `AdministrativeDivision` | 契约，无数据 | **GB/T 2260** |

### `CountryOrRegion`

每个项带五个字段：

```java
CountryOrRegion.CHN  →  code="CN", label="中国", englishName="China",
                        alpha3="CHN", callingCode="86"
```

- `code` — ISO 3166-1 **alpha-2**（两字母），作为主键
- `alpha3` — ISO 3166-1 alpha-3（三字母）
- `callingCode` — ITU-T E.164 国际电话区号

主键用 alpha-2 而不是 alpha-3，因为 alpha-2 更常见（域名、货币对、各种 API）。

### `AdministrativeDivision` 为什么只有契约

GB/T 2260 的行政区划有 3000+ 条县级单位，且**每年都在变**（撤县设区、合并、改名）。

放进库里意味着：

- jar 体积增加几 MB
- 数据版本被锁死，使用者无法选择更新
- 每次区划调整都要发版

所以 `standard4j` 只定义结构和查询契约：

```java
public interface AdministrativeDivision extends HierarchicalCode {
    // level() 省/市/县/乡
    // parentCode() 上级
}

public interface AdministrativeDivisionRepository
        extends HierarchicalCodeRepository<AdministrativeDivision> {
    // childrenOf(parentCode) 由实现方提供
}
```

数据来源有三条常见路径：

1. **国家统计局网站** — 每年发布，权威但格式是 HTML/Excel
2. **民政部行政区划代码** — 官方公告
3. **第三方维护的 JSON** — 如 `modood/Administrative-divisions-of-China`

使用方自己选一个，自己决定更新节奏。

---

## 语言（`i18n`）

| 枚举 | 项数 | 标准 |
|---|---|---|
| `Language` | 25 | **ISO 639-1** |

只收录**使用人数超过 5000 万**的语言子集，不是 ISO 639-1 全量（184 种）。

理由：全量里大部分是使用人数极少的语言，实际业务中不会出现；25 种覆盖了全球 95% 以上人口。需要冷门语言时走 `CodeRepository` 契约。

---

## 货币（`money`）

| 枚举 | 项数 | 标准 |
|---|---|---|
| `Currency` | **179** | **ISO 4217** |

ISO 4217 现行全量。每个项带：

```java
Currency.CNY  →  code="CNY", numericCode="156", label="人民币", minorUnits=2
Currency.JPY  →  code="JPY", numericCode="392", label="日元",   minorUnits=0
```

`numericCode` 是 ISO 4217 的三位数字码（跨境结算、SWIFT 报文用）。

`minorUnits` 是**最小单位精度**——JPY 是 0（没有分），KWD 是 3（1 第纳尔 = 1000 费尔）。这个字段决定了 `Money.toMinor()` 怎么算。

详见 [MONEY.md](MONEY.md)。

---

## 契约而非数据（`platform` / `industry`）

这两个包的枚举里**没有任何数据**，只有接口。

### `platform`

```java
public interface Platform extends Code {
    // 平台标识：如 ios / android / wechat / web
}

public interface PlatformApplication extends Code {
    Platform platform();          // 所属平台
    // 应用标识：如同一平台下的多个小程序
}
```

具体码值由需求方定义——"我们支持哪些平台"是业务决策，不是标准能给答案的。

### `industry`

```java
public interface Industry extends HierarchicalCode {
    // GB/T 4754 的行业分类，四级树形
}
```

GB/T 4754 有 1000+ 条，且每 5~10 年修订一次（2011 → 2017 → 后续）。和数据策略一致：给契约，数据谁用谁实现。

---

## 汇总：谁内置数据，谁只给契约

| 类别 | 例子 | 策略 | 理由 |
|---|---|---|---|
| 极稳定小字典 | `Gender`(4)、`MaritalStatus`(8) | 枚举内置 | 几乎不变，体量极小 |
| 稳定中等字典 | `Currency`(179)、`CountryOrRegion`(250) | 枚举内置 | 变化慢（几年一次），体量可接受 |
| 稳定较大字典 | `EthnicGroup`(120)、`Degree`(57) | 枚举内置 | 有国标冻结，不会变 |
| 频繁变动 | `AdministrativeDivision` | **只给契约** | 每年调整 |
| 周期性修订 | `Industry` | **只给契约** | 5~10 年修订 |
| 业务自定义 | `Platform`、`PlatformApplication`、`Occupation` | **只给契约** | 各公司不同 |

判断标准：**数据是否稳定 + 体量是否可控**。两者都满足才内置。

---

## 相关文档

- [CODES.md](CODES.md) — 字典的统一接口与查找口径
- [ARCHITECTURE.md](ARCHITECTURE.md) — 数据策略的完整论述
- [MONEY.md](MONEY.md) — `Currency` 与金额模型
- [SENSITIVE.md](SENSITIVE.md) — `IdCardType` 作为 `MaskRule`
