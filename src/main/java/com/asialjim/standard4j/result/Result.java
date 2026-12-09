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

package com.asialjim.standard4j.result;

import com.asialjim.standard4j.exception.ResCode;

import java.util.Objects;

/**
 * 统一响应体 —— 成功/失败、错误码、数据与分页元数据。
 *
 * <p>本类型只描述<b>响应</b>结构：分页请求参数（页码、页大小等）属于调用方入参，
 * 不进入标准库；分页响应元数据由 {@link PageMeta} 承载，包含当前页、总页数、
 * 当前页大小与总记录数。</p>
 *
 * <p>成功响应的码值约定为 {@code "0"}；失败响应的码值与状态码由 {@link ResCode} 提供。</p>
 *
 * @param success 是否成功
 * @param status  HTTP 语义状态码
 * @param code    业务响应码
 * @param message 提示消息
 * @param data    业务数据
 * @param <T>     业务数据类型
 * @author <a href="mailto:asialjim@hotmail.com">Asial Jim</a>
 * @since 1.0.0
 */
public record Result<T>(boolean success, int status, String code, String message, T data) {

    /** 成功响应码 */
    public static final String SUCCESS_CODE = "0";

    /** 成功提示 */
    public static final String SUCCESS_MESSAGE = "OK";

    public Result {
        Objects.requireNonNull(code, "code 不能为空");
        if (message == null)
            message = "";
    }

    /**
     * 成功响应（无数据）
     *
     * @param <T> 业务数据类型
     * @return {@link Result}
     */
    public static <T> Result<T> ok() {
        return new Result<>(true, 200, SUCCESS_CODE, SUCCESS_MESSAGE, null);
    }

    /**
     * 成功响应
     *
     * @param data 业务数据
     * @param <T>  业务数据类型
     * @return {@link Result}
     */
    public static <T> Result<T> ok(T data) {
        return new Result<>(true, 200, SUCCESS_CODE, SUCCESS_MESSAGE, data);
    }



    /**
     * 失败响应
     *
     * @param resCode 响应码
     * @param <T>     业务数据类型
     * @return {@link Result}
     */
    public static <T> Result<T> fail(ResCode resCode) {
        Objects.requireNonNull(resCode, "resCode 不能为空");
        return new Result<>(false, resCode.getStatus(), resCode.getCode(), resCode.getMsg(), null);
    }

    /**
     * 失败响应（自定义消息）
     *
     * @param resCode 响应码
     * @param message 自定义消息
     * @param <T>     业务数据类型
     * @return {@link Result}
     */
    public static <T> Result<T> fail(ResCode resCode, String message) {
        Objects.requireNonNull(resCode, "resCode 不能为空");
        return new Result<>(false, resCode.getStatus(), resCode.getCode(),
                message == null ? resCode.getMsg() : message, null);
    }

    /**
     * 失败响应（显式码值与状态码）
     *
     * @param status  HTTP 语义状态码
     * @param code    业务响应码
     * @param message 提示消息
     * @param <T>     业务数据类型
     * @return {@link Result}
     */
    public static <T> Result<T> fail(int status, String code, String message) {
        return new Result<>(false, status, code, message, null);
    }





}
