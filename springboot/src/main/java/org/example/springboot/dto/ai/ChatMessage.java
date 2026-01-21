package org.example.springboot.dto.ai;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

/**
 * @Author: Ynw
 * @Date: 2025/12/22/20:34
 * @Description:
 */
@NoArgsConstructor  // 无参构造（必须保留，JSON反序列化需要）
@AllArgsConstructor // 新增：全参构造方法（解决new ChatMessage(role, content)报错）
public class ChatMessage {
    // 角色：user(用户)、assistant(助手)、system(系统提示)
    private String role;
    // 消息内容
    private String content;

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
