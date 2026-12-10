# 命名标准（`entity`）

这一包最容易被误解。它**不是**"标准实体类"，而是**标准字段集的接口**——每个接口约定一组语义明确的字段及其类型。

---

## 为什么是接口而不是基类

如果做成基类：

```java
class BasePerson { String name; Gender gender; ... }     // ← 不这么做
class Employee extends BasePerson { }
```

问题：

1. **Java 单继承**。一个实体既想是"人"又想是"组织"怎么办？
2. **字段污染**。`Employee` 不需要 `certificateNo`，但继承了就有。
3. **类型锁定**。基类字段改类型，所有子类跟着改。

用可组合接口：

```java
class Employee implements Nameable, Genderable, BirthDateable, Auditable { }
class Company  implements Organizationable, Addressable, Auditable { }
```

按需组合，没有的字段就不实现。

---

## 接口清单

### 自然人相关

| 接口 | 字段 | 说明 |
|---|---|---|
| `Nameable` | `name`、`formerName` | 姓名与曾用名 |
| `Genderable` | `gender: Gender` | 性别，类型绑定 `Gender` 枚举 |
| `BirthDateable` | `birthDate: LocalDate` | 出生日期，另提供 `getYear()` / `getMonthValue()` / `getDayOfMonth()` 派生 |
| `Ethnicable` | `ethnicGroup: EthnicGroup` | 民族 |
| `Certifiable` | `certificateType`、`certificateNo`、`certificateName`、`certificateIssuer`、`certificateValidFrom`、`certificateValidTo` | **证件**六要素 |

`Certifiable` 是六个字段一起——因为证件必须成套出现，只给号码不给类型没有意义。

### 联系方式

| 接口 | 字段 | 说明 |
|---|---|---|
| `Contactable` | `mobile`、`telephone`、`email` | 手机、座机、邮箱 |

### 地址

| 接口 | 字段 | 说明 |
|---|---|---|
| `Addressable` | `provinceCode`、`cityCode`、`districtCode`、`detailAddress` | 三级行政区划码 + 详细地址 |

用码值而不是文本，因为行政区划会变（撤县设区、改名），码值稳定。

### 组织

| 接口 | 字段 | 说明 |
|---|---|---|
| `Organizationable` | `organizationName`、`unifiedSocialCreditCode`、`legalRepresentative` | 组织名、统一社会信用代码、法定代表人 |

### 树形

| 接口 | 字段 | 说明 |
|---|---|---|
| `Treeable` | `parentId`、`level`、`path` | 父节点、层级、物化路径 |

`path` 是物化路径（如 `/1/5/23/`），用于避免递归查询。

### 生命周期与审计

| 接口 | 字段 | 说明 |
|---|---|---|
| `Auditable` | `createdAt`、`createdBy`、`updatedAt`、`updatedBy` | 创建/更新审计 |
| `SoftDeletable` | `deleted: boolean` | 软删除标记 |
| `Versionable` | `version: int` | 乐观锁版本号 |
| `LifeCycle<S extends Code>` | `state: S` | 状态机，状态类型由业务决定 |

`LifeCycle` 是泛型的——订单状态、审批状态、任务状态各不相同，用 `S extends Code` 约束成字典即可。

---

## 用法

```java
import com.asialjim.standard4j.entity.*;
import com.asialjim.standard4j.human.Gender;
import java.time.LocalDate;

public class Employee implements
        Nameable, Genderable, BirthDateable, Ethnicable,
        Contactable, Certifiable, Auditable, SoftDeletable, Versionable {

    private String name;
    private String formerName;
    private Gender gender;
    private LocalDate birthDate;
    private EthnicGroup ethnicGroup;
    private String mobile;
    private String telephone;
    private String email;
    private IdCardType certificateType;
    private String certificateNo;
    private String certificateName;
    private String certificateIssuer;
    private LocalDate certificateValidFrom;
    private LocalDate certificateValidTo;
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;
    private Boolean deleted;
    private Integer version;

    // getter / setter 按接口约定实现（这里省略）
}
```

---

## 好处：按能力声明参数

有了接口，"只接受能发短信的对象"可以写进签名：

```java
public void sendVerificationCode(Contactable target) {
    String mobile = target.getMobile();
    if (mobile == null)
        throw new BusinessException(...);
    smsService.send(mobile, code);
}
```

调用方传任何实现了 `Contactable` 的对象都行，编译期就能检查。

同样的思路适用于：

```java
void audit(Auditable entity);              // 只需审计字段
void mask(Contactable entity);             // 只需联系方式
List<Treeable> buildTree(List<Treeable> flat);
```

---

## 字段类型的强制约束

这是接口相对基类的另一个优势。`Genderable` 的签名是：

```java
Gender getGender();
void setGender(Gender gender);
```

不是 `String`、不是 `int`、不是 `Object`。

所以不可能出现：

```java
person.setGender("男");        // ← 编译不过
person.setGender(1);           // ← 编译不过
```

跨模块传递时，接收方看到 `Genderable` 就知道 `getGender()` 返回的一定是标准枚举，能直接调 `getCode()` / `getLabel()` / `view()`。

---

## 不做的事

**不提供实体基类。** 没有 `AbstractEntity`、`BaseEntity`。实体该继承什么由业务决定（可能要继承 ORM 框架的基类）。

**不提供校验注解。** `Certifiable` 只约定字段，不校验身份证号格式。校验在 `sensitive4j` / `web4j` 或业务层做。

**不绑定持久化框架。** 接口里没有任何 JPA / MyBatis 注解。

---

## 相关文档

- [DICTIONARIES.md](DICTIONARIES.md) — 字段类型引用的字典枚举
- [ARCHITECTURE.md](ARCHITECTURE.md) — 包职责
