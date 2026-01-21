package org.example.springboot.dto.ai;

import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * @Author: Ynw
 * @Date: 2025/12/22/20:35
 * @Description:
 */
@NoArgsConstructor
public class SessionContext {
    // 会话唯一标识
    private String sessionId;
    // 对话历史
    private List<ChatMessage> messageHistory;
    // 创建时间（毫秒）
    private Long createTime;
    // 累计Token数
    private Integer totalTokens;

    public SessionContext(String sessionId) {
        this.sessionId = sessionId;
        this.messageHistory = new ArrayList<>();
        this.createTime = System.currentTimeMillis();
        this.totalTokens = 0;
    }

    /**
     * 追加消息并管控Token
     */
    public void addMessage(String role, String content, Integer tokens) {
        this.messageHistory.add(new ChatMessage(role, content));
        this.totalTokens += tokens;

        // 超过最大Token数，截断最早的消息（保留最近20条）
        int maxMsgCount = 20;
        if (this.messageHistory.size() > maxMsgCount) {
            this.messageHistory = this.messageHistory.subList(this.messageHistory.size() - maxMsgCount, this.messageHistory.size());
            this.totalTokens -= 100; // 粗略扣减Token（可根据实际调整）
        }
    }

    /**
     * 重载：追加消息（不传Token，默认Token数为0）
     * 适用于暂时无法获取Token的场景（如流式片段、测试场景）
     */
    public void addMessage(String role, String content) {
        addMessage(role, content, 0); // 调用带Token的核心方法
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public List<ChatMessage> getMessageHistory() {
        return messageHistory;
    }

    public void setMessageHistory(List<ChatMessage> messageHistory) {
        this.messageHistory = messageHistory;
    }

    public Long getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Long createTime) {
        this.createTime = createTime;
    }

    public Integer getTotalTokens() {
        return totalTokens;
    }

    public void setTotalTokens(Integer totalTokens) {
        this.totalTokens = totalTokens;
    }
}
