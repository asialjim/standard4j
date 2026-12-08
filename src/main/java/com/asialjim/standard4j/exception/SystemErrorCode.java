/*
 * Copyright 2014-2025 <a href="mailto:asialjim@qq.com">Asial Jim</a>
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

package com.asialjim.standard4j.exception;

/**
 * 系统级错误码枚举 —— <b>只收录系统自身故障类错误</b>（依赖不可用、系统繁忙、内部错误等）。
 *
 * <p>边界约定：因用户造成的错误（请求非法、未登录、无权访问、资源不存在等
 * HTTP 4xx 语义）不在本枚举收录，由业务/接入层自行定义错误码枚举并实现
 * {@link ResCode}，避免系统故障码与用户错误码混为一谈。</p>
 *
 * <p><b>编码格式：四段语义</b></p>
 * <pre>
 *   {库前缀} . {域} . {主体} . {结果}
 *      STD      SYSTEM   ERROR    UNKNOWN
 * </pre>
 * <ul>
 *     <li><b>库前缀</b>：{@code STD}（standard4j），与使用方的业务码区分</li>
 *     <li><b>域</b>：哪块能力，如 {@code SYSTEM}、{@code CODE}、{@code MONEY}</li>
 *     <li><b>主体</b>：域内的具体对象，如 {@code ERROR}、{@code VALUE}、{@code CURRENCY}</li>
 *     <li><b>结果</b>：怎么失败了，如 {@code UNKNOWN}、{@code BUSY}、{@code MISMATCH}</li>
 * </ul>
 *
 * <p><b>语义码只增不改。</b>把 {@code BUSY} 改成 {@code TOO_BUSY}，所有按前者写的
 * 客户端分支会同时失效。新增场景要新开一个码。</p>
 *
 * <p><b>本枚举只收系统级错误</b>——框架内部确认的故障、编程错误、基础设施异常。
 * 特定域的码放到各自的枚举里：{@code money.MoneyErrorCode}、{@code code.CodeErrorCode}。
 * 不要把业务语义塞进来——币种校验失败、字典码查不到，都与"系统"无关。</p>
 *
 * <p>历史遗留的纯数字码（{@code "-2"} 系统繁忙、{@code "500"} 内部错误）已在本轮
 * 统一为语义码——它们与 HTTP 状态码字面相同，容易在日志里造成误会。</p>
 *
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 * @since 1.0.0
 */
public enum SystemErrorCode implements ResCode {

    /**
     * 未知错误（本库约定的宽容解析兜底项）。
     *
     * <p>面对的是"连分类都做不到"的异常，所以主体是 {@code ERROR}、结果是 {@code UNKNOWN}。
     */
    UNKNOWN("STD.SYSTEM.ERROR.UNKNOWN", "未知错误", 500),

    /**
     * 系统繁忙（HTTP 503 语义）。
     *
     * <p>与 {@link #INTERNAL_ERROR} 的区别：这里是<b>暂时性</b>的过载，重试有意义；
     * 后者是确定的故障，重试无用。
     */
    SYSTEM_BUSY("STD.SYSTEM.SERVICE.BUSY", "系统繁忙", 503),

    /**
     * 系统内部错误（HTTP 500）。
     */
    INTERNAL_ERROR("STD.SYSTEM.INTERNAL.ERROR", "系统内部错误", 500),


    ;

    private final String code;
    private final String label;
    private final int status;

    SystemErrorCode(String code, String label, int status) {
        this.code = code;
        this.label = label;
        this.status = status;
    }

    @Override
    public String getCode() {
        return this.code;
    }

    @Override
    public String getLabel() {
        return this.label;
    }

    @Override
    public int getStatus() {
        return this.status;
    }

    /**
     * UNKNOWN 项静态访问器
     *
     * @return {@link #UNKNOWN}
     */
    public static SystemErrorCode unknown() {
        return UNKNOWN;
    }
}
