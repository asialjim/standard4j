# 货币与金额（`money`）

用 `double` 表示金额是 bug，不是风格问题。`money` 包的存在就是为了让这件事在类型层面不可能发生。

---

## `Currency`

```java
public enum Currency implements Code {
    CNY("CNY", "人民币", "Chinese Yuan", "156", 2),
    JPY("JPY", "日元",   "Japanese Yen",  "392", 0),
    KWD("KWD", "科威特第纳尔", "Kuwaiti Dinar", "414", 3),
    // ... 共 179 项，ISO 4217 现行全量
}
```

五个字段：

| 字段 | 含义 | 用途 |
|---|---|---|
| `code` | ISO 4217 字母码（三位大写） | 主键，最常用 |
| `label` | 中文名 | 展示 |
| `enName` | 英文名 | 展示、对接 |
| `numericCode` | ISO 4217 数字码（三位） | SWIFT 报文、跨境结算 |
| `minorUnit` | 最小单位精度 | 金额精度、`toMinor()` 换算 |

### `minorUnit` 为什么重要

不是所有货币都是两位小数：

| 货币 | minorUnit | 1 单位 = |
|---|---|---|
| `CNY` | 2 | 100 分 |
| `JPY` | 0 | 1 円（没有分） |
| `KWD` | 3 | 1000 费尔 |
| `BTC` | 8 | 1 亿聪（若收录） |

如果代码里写死 `amount.setScale(2)`，日元金额会被四舍五入，科威特第纳尔会丢失精度。

`Money` 的构造器用 `currency.getMinorUnit()` 来定标：

```java
public Money {
    Objects.requireNonNull(amount, "金额不能为空");
    Objects.requireNonNull(currency, "币种不能为空");
    if (currency.getMinorUnit() >= 0)
        amount = amount.setScale(currency.getMinorUnit(), RoundingMode.UNNECESSARY);
}
```

注意 `RoundingMode.UNNECESSARY`——**多余的小数位直接抛异常**，不静默四舍五入。传 `19.999` 元进来会失败，逼调用方明确自己想要什么。

---

## `Money`

```java
public record Money(BigDecimal amount, Currency currency) implements Comparable<Money> { }
```

不可变 record。所有运算返回新实例。

### 构造

```java
// 从金额构造
Money price = Money.of(new BigDecimal("19.99"), Currency.CNY);

// 从最小单位构造（分）
Money same = Money.ofMinor(1999, Currency.CNY);      // 19.99 CNY

// 从 double 构造？—— 没有这个方法，故意的
```

### 运算

```java
Money a = Money.of(new BigDecimal("19.99"), Currency.CNY);
Money b = Money.of(new BigDecimal("5.01"),  Currency.CNY);

Money sum  = a.add(b);        // 25.00 CNY
Money diff = a.subtract(b);   // 14.98 CNY

// 币种不同 → 抛 BusinessException(MoneyErrorCode.CURRENCY_MISMATCH)
Money usd = Money.of(new BigDecimal("10.00"), Currency.USD);
a.add(usd);                   // ✗ 抛异常
```

**不做隐式汇率转换。** 汇率是业务决策，涉及时间点、来源、精度，库不该替调用方决定。需要换算时由业务层显式转换后再相加。

### 最小单位

```java
Money m = Money.of(new BigDecimal("19.99"), Currency.CNY);
long minor = m.toMinor();                       // 1999

Money jpy = Money.of(new BigDecimal("1000"), Currency.JPY);
jpy.toMinor();                                  // 1000（JPY 的 minorUnit 是 0）
```

`toMinor()` 对接支付网关时最常用——微信、支付宝、银联的 API 都收整数分。

### 比较

```java
if (a.compareTo(b) > 0) { ... }
```

`Comparable<Money>` 只允许同币种比较，跨币种抛异常。

---

## 与数据库的配合

**列类型**：`DECIMAL(p, s)`，不要 `DOUBLE` / `FLOAT`。

```sql
CREATE TABLE orders (
    amount        DECIMAL(19, 4) NOT NULL,
    currency_code VARCHAR(3)     NOT NULL
);
```

**精度选择**：`s` 至少 2，如果业务涉及科威特第纳尔之类要 3，涉及加密货币要更多。`p` 按业务规模定，19 位足够大额交易。

**读出来**：

```java
BigDecimal amount = rs.getBigDecimal("amount");       // 不是 getDouble！
Currency currency = Currency.of(rs.getString("currency_code"));

Money money = Money.of(amount, currency);
```

`ResultSet.getDouble()` 会丢掉精度——即使数据库里存的是精确的 `DECIMAL`。

---

## 序列化

`Money` 是 record，Jackson 默认输出：

```json
{ "amount": 19.99, "currency": "CNY" }
```

**注意**：`19.99` 作为 JSON number 传给 JavaScript，前端可能解析成浮点。如果前端要做金额运算，应该：

- 传最小单位整数：`{ "minor": 1999, "currency": "CNY" }`
- 或者传字符串：`{ "amount": "19.99", "currency": "CNY" }`

这是序列化适配层的事，`standard4j` 只提供数据结构，不改默认行为。

---

## 常见坑

**`new BigDecimal(0.1)`**

```java
new BigDecimal(0.1);              // 0.1000000000000000055511151231257827...
new BigDecimal("0.1");            // 0.1  ← 用字符串
BigDecimal.valueOf(0.1);          // 0.1  ← 也可以用这个
```

`Money.of` 接受 `BigDecimal`，但如果你从 `double` 造 `BigDecimal` 就已经错了。

**`equals` vs `compareTo`**

```java
BigDecimal a = new BigDecimal("1.0");
BigDecimal b = new BigDecimal("1.00");
a.equals(b);        // false —— scale 不同
a.compareTo(b);     // 0    —— 数值相同
```

所以 `Money` 的 `compareTo` 走 `BigDecimal.compareTo`。但要注意 record 自动生成的 `equals` 用的是 `BigDecimal.equals`，两个数值相等但 scale 不同的 `Money` 会被判不等。

`Money` 构造器统一 `setScale(currency.getMinorUnit())` 后，同币种的 `Money` scale 总是一致，这个问题在正常情况下不会出现。

**除不尽**

`Money` 没有 `divide` 方法。分摊、折扣、汇率换算都会产生除不尽的情况，舍入策略是业务决策：

```java
// 业务层自己做
BigDecimal share = total.amount()
    .divide(new BigDecimal("3"), 2, RoundingMode.HALF_UP);
```

库强制你在这里停下来想一下——这是好事。

---

## 相关文档

- [DICTIONARIES.md](DICTIONARIES.md) — `Currency` 的 ISO 4217 依据
- [EXCEPTION.md](EXCEPTION.md) — `MoneyErrorCode` 与异常体系
