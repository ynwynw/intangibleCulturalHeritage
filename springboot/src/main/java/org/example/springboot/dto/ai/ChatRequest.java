package org.example.springboot.dto.ai;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * @Author: Ynw
 * @Date: 2025/12/22/20:42
 * @Description:
 */
public class ChatRequest {
    // 会话ID（不传则自动创建）
    @Schema(description = "会话ID", required = true)
    @NotBlank(message = "会话ID不能为空")
    private String sessionId;
    // 提问内容
    @Schema(description = "用户消息", required = true)
    @NotBlank(message = "用户消息不能为空")
    private String userMessage;

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getUserMessage() {
        return userMessage;
    }

    public void setUserMessage(String userMessage) {
        this.userMessage = userMessage;
    }
}
