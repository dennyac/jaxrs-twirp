// Copyright 2026 the jaxrs-twirp authors
// SPDX-License-Identifier: Apache-2.0

package com.dennyac.twirp;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * JSON-serializable shape of a Twirp error response body:
 * <pre>
 * {
 *   "code": "not_found",
 *   "msg":  "hat 42 does not exist",
 *   "meta": { "key": "value" }     // optional, omitted when empty
 * }
 * </pre>
 */
@JsonPropertyOrder({"code", "msg", "meta"})
public final class TwirpError {

    private final String code;
    private final String msg;
    private final Map<String, String> meta;

    public TwirpError(
            @JsonProperty("code") String code,
            @JsonProperty("msg")  String msg,
            @JsonProperty("meta") Map<String, String> meta) {
        this.code = code;
        this.msg = Objects.requireNonNullElse(msg, "");
        this.meta = meta == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(meta));
    }

    public static TwirpError of(TwirpException exception) {
        return new TwirpError(
                exception.getErrorCode().wireValue(),
                exception.getMessage(),
                exception.getMeta());
    }

    public static TwirpError of(ErrorCode code, String message) {
        return new TwirpError(code.wireValue(), message, Collections.emptyMap());
    }

    @JsonProperty("code")
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public String getCode() {
        return code;
    }

    @JsonProperty("msg")
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public String getMsg() {
        return msg;
    }

    @JsonProperty("meta")
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public Map<String, String> getMeta() {
        return meta;
    }
}
