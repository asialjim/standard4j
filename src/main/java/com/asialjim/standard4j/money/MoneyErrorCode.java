/*
 * Copyright 2014-2026 <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.asialjim.standard4j.money;

import com.asialjim.standard4j.exception.ResCode;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 货币域的错误码。
 *
 * <p>从 {@code SystemErrorCode} 里独立出来：币种校验失败与"系统"没有关系，
 * 把它挂在系统码下会让排查时误以为是框架故障。
 *
 * <p>格式与其他库一致——四段语义 {@code {库前缀}.{域}.{主体}.{结果}}：
 * <pre>
 *   STD . MONEY . CURRENCY . MISMATCH
 * </pre>
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 * @since 1.0.0
 */
@Getter
@AllArgsConstructor
public enum MoneyErrorCode implements ResCode {

    /**
     * 币种不一致。
     *
     * <p>两侧金额的币种不同时直接运算或比较。这是<b>编程错误</b>——
     * 不同币种的金额本就不允许直接运算，必须先换算。HTTP 400。
     */
    CURRENCY_MISMATCH("STD.MONEY.CURRENCY.MISMATCH", "币种不一致", 400),
    ;

    /**
     * 错误码，四段语义：{@code STD.{域}.{主体}.{结果}}。
     */
    private final String code;

    /**
     * 提示信息。
     */
    private final String label;

    /**
     * HTTP 语义状态码。
     */
    private final int status;
}
