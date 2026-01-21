package org.example.springboot.controller;

import com.alibaba.fastjson.JSON;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.springboot.ai.HeritageAssistantService;
import org.example.springboot.common.Result;
import org.example.springboot.dto.ai.ChatRequest;
import org.example.springboot.dto.ai.ChatResponse;
import org.example.springboot.dto.ai.SessionContext;
import org.example.springboot.dto.ai.SessionManager;
import org.example.springboot.dto.response.AiChatMessageResponseDTO;
import org.example.springboot.dto.response.AiChatSessionResponseDTO;
import org.example.springboot.entity.AiChatMessage;
import org.example.springboot.entity.AiChatSession;
import org.example.springboot.service.AiChatSessionService;
import org.example.springboot.service.TongyiQianwenService;
import org.example.springboot.util.JwtTokenUtils;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.stream.Collectors;

/**
 * @Author: Ynw
 * @Date: 2025/12/22/20:50
 * @Description:
 */
@RestController
@RequestMapping("/ai-chat")
@Slf4j
@RequiredArgsConstructor
public class TongyiChatController {
    private final TongyiQianwenService tongyiQianwenService;
    private final SessionManager sessionManager;
    private final AiChatSessionService sessionService;

    /**
     * 非流式聊天接口
     */
    @PostMapping("/chat")
    public ChatResponse chatNonStream(@RequestBody ChatRequest request) {
        return tongyiQianwenService.chatNonStream(request.getSessionId(), request.getUserMessage());
    }

    /**
     * 流式聊天接口（SSE）
     */
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> chatStream(@Valid @RequestBody ChatRequest request,
                                   HttpServletResponse response) {
        response.setHeader("X-Accel-Buffering", "no"); // 禁用Nginx缓冲
        response.setHeader("Cache-Control", "no-cache, no-store"); // 禁用浏览器缓冲
        response.setHeader("Pragma", "no-cache");
        response.setCharacterEncoding("UTF-8");
        Long userId = JwtTokenUtils.getCurrentUserId();
        // 验证权限
        if (!sessionService.isSessionOwnedByUser(request.getSessionId(), userId)) {
            return Flux.just("data: 无权访问此会话\n\n");
        }
        log.info("开始流式对话，sessionId: {}, userId: {}", request.getSessionId(), userId);
        return tongyiQianwenService.chatStream(request.getSessionId(), request.getUserMessage())
                .map(chatResponse -> "data: " + JSON.toJSONString(chatResponse) + "\n\n");
    }

    /**
     * 保存流式完整回复
     */
    @PostMapping("/save-stream-answer")
    public ChatResponse saveStreamAnswer(
            @RequestParam String sessionId,
            @RequestParam String answer,
            @RequestParam(required = false, defaultValue = "0") Integer tokens) {
        return tongyiQianwenService.saveStreamAnswer(sessionId, answer, tokens);
    }

    /**
     * 清空会话
     */
    @PostMapping("/clear-session")
    public ChatResponse clearSession(@RequestParam String sessionId) {
        ChatResponse response = new ChatResponse();
        try {
            sessionManager.clearSessionContext(sessionId);
            response.setSuccess(true);
            response.setMessage("会话已清空");
        } catch (Exception e) {
            response.setSuccess(false);
            response.setMessage(e.getMessage());
        }
        return response;
    }

    /**
     * 删除会话
     */
    @DeleteMapping("/session/{sessionId}")
    @Operation(summary = "删除会话")
    public Result<Void> deleteSession(@PathVariable String sessionId) {
        Long userId = JwtTokenUtils.getCurrentUserId();

        // 验证权限
        if (!sessionService.isSessionOwnedByUser(sessionId, userId)) {
            return Result.error("无权访问此会话");
        }

        sessionService.deleteSession(sessionId);
        sessionManager.clearSessionContext(sessionId);
        return Result.success();
    }

    /**
     * 创建新会话
     */
    @GetMapping("/create-session")
    public ChatResponse createSession() {
        ChatResponse response = new ChatResponse();
        try {
            String sessionId = sessionManager.generateSessionId();
            SessionContext context = new SessionContext(sessionId);
            sessionManager.saveSessionContext(context);

            response.setSuccess(true);
            response.setSessionId(sessionId);
            response.setMessage("会话创建成功");
        } catch (Exception e) {
            response.setSuccess(false);
            response.setMessage(e.getMessage());
        }
        return response;
    }

    /**
     * 创建新会话
     */
    @PostMapping("/session/start")
    @Operation(summary = "创建新会话")
    public Result<String> startSession(@RequestParam(required = false) String title) {
        Long userId = JwtTokenUtils.getCurrentUserId();
        String sessionId = sessionService.createSession(userId, title);
        return Result.success(sessionId);
    }

    /**
     * 获取用户所有会话列表
     */
    @GetMapping("/session/list")
    @Operation(summary = "获取会话列表")
    public Result<List<AiChatSessionResponseDTO>> getSessionList() {
        Long userId = JwtTokenUtils.getCurrentUserId();
        List<AiChatSession> sessions = sessionService.getUserSessions(userId);

        List<AiChatSessionResponseDTO> dtoList = sessions.stream()
                .map(session -> AiChatSessionResponseDTO.builder()
                        .sessionId(session.getSessionId())
                        .title(session.getTitle())
                        .createTime(session.getCreateTime())
                        .updateTime(session.getUpdateTime())
                        .build())
                .collect(Collectors.toList());

        return Result.success(dtoList);
    }

    /**
     * 获取会话消息历史
     */
    @GetMapping("/session/{sessionId}/messages")
    @Operation(summary = "获取会话消息历史")
    public Result<List<AiChatMessageResponseDTO>> getSessionMessages(@PathVariable String sessionId) {
        Long userId = JwtTokenUtils.getCurrentUserId();

        // 验证权限
        if (!sessionService.isSessionOwnedByUser(sessionId, userId)) {
            return Result.error( "无权访问此会话");
        }

        List<AiChatMessage> messages = sessionService.getSessionMessages(sessionId);

        List<AiChatMessageResponseDTO> dtoList = messages.stream()
                .map(msg -> AiChatMessageResponseDTO.builder()
                        .id(msg.getId())
                        .role(msg.getRole())
                        .content(msg.getContent())
                        .createTime(msg.getCreateTime())
                        .build())
                .collect(Collectors.toList());

        return Result.success(dtoList);
    }

    /**
     * 更新会话标题
     */
    @PutMapping("/session/{sessionId}/{title}")
    @Operation(summary = "更新会话标题")
    public Result<Void> updateSessionTitle(
            @PathVariable String sessionId,
            @PathVariable String title
    ) {
        Long userId = JwtTokenUtils.getCurrentUserId();

        // 验证权限
        if (!sessionService.isSessionOwnedByUser(sessionId, userId)) {
            return Result.error("无权访问此会话");
        }

        sessionService.updateSessionTitle(sessionId, title);
        return Result.success();
    }

}
