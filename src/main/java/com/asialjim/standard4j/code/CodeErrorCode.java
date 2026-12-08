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
package com.asialjim.standard4j.code;

import com.asialjim.standard4j.exception.ResCode;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 字典码域的错误码。
 *
 * <p>从 {@code SystemErrorCode} 里独立出来：字典码查找失败与"系统"没有关系，
 * 挂在系统码下会让排查时误以为是框架故障。
 *
 * <p>格式与其他库一致——四段语义 {@code {库前缀}.{域}.{主体}.{结果}}：
 * <pre>
 *   STD . CODE . VALUE . UNMATCHED
 * </pre>
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 * @since 1.0.0
 */
@Getter
@AllArgsConstructor
public enum CodeErrorCode implements ResCode {

    /**
     * 未知的字典码值（HTTP 400）。
     *
     * <p>从这里抛出的场景是<b>严格查找</b>（{@code of}）未命中。宽容解析
     * （{@code ofNullable} / {@code ofOrDefault}）才是面向用户输入的正确入口，
     * 走它就不会走到这里；会走到说明调用方没有先行校验，属内部一致性错误。
     */
    UNMATCHED_CODE("STD.CODE.VALUE.UNMATCHED", "未知的字典码值", 400),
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
