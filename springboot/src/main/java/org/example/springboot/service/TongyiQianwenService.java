package org.example.springboot.service;

import com.alibaba.fastjson2.JSON;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.springboot.dto.ai.Accumulator;
import org.example.springboot.dto.ai.ChatResponse;
import org.example.springboot.dto.ai.SessionContext;
import org.example.springboot.dto.ai.SessionManager;
import org.example.springboot.dto.ai.TongyiQianwenResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.function.Tuple2;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * @Author: Ynw
 * @Date: 2025/12/22/20:47
 * @Description:
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TongyiQianwenService {
    private final SessionManager sessionManager;

    @Value("${tongyi.qianwen.api-key}")
    private String apiKey;

    @Value("${tongyi.qianwen.api-url}")
    private String apiUrl;

    @Value("${tongyi.qianwen.model}")
    private String model;

    @Value("${tongyi.qianwen.session.max-tokens:8000}")
    private Integer maxTokens;
    @Autowired
    private AiChatSessionService sessionService;

    /**
     * 构建请求头（API Key认证）
     */
    private HttpHeaders buildHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "api-key " + apiKey);
        headers.set("X-DashScope-SSE", "enable");
        return headers;
    }

    /**
     * 构建请求体（带会话上下文）
     */
    private Map<String, Object> buildRequestBody(SessionContext context, String prompt, boolean stream) {
        // 追加用户提问到上下文（临时，未保存）
        context.addMessage("user", prompt, 0);

        // 检查Token超限
        if (context.getTotalTokens() > maxTokens) {
            throw new RuntimeException("会话Token数超过上限：" + maxTokens);
        }

        Map<String, Object> body = new HashMap<>();
        body.put("model", model);
        body.put("input", Map.of("messages", context.getMessageHistory()));
        body.put("parameters", Map.of(
                "stream", stream,
                "temperature", 0.7,
                "result_format", "text",
                "max_tokens", maxTokens, // 剩余Token数
                "incremental_output",true // 关键：增量返回片段
        ));
        return body;
    }

    /**
     * 非流式聊天（一次性返回）
     */
    public ChatResponse chatNonStream(String sessionId, String prompt) {
        log.info("开始AI对话（非流式），sessionId: {}, userMessage: {}", sessionId, prompt);

        // 保存用户消息
        sessionService.saveMessage(sessionId, "user", prompt);
        ChatResponse response = new ChatResponse();
        try {
            // 1. 获取会话上下文
            SessionContext context = sessionManager.getSessionContext(sessionId);

            // 2. 构建请求体
            Map<String, Object> requestBody = buildRequestBody(context, prompt, false);

            // 3. 调用通义千问API
            Mono<String> responseMono = WebClient.create()
                    .post()
                    .uri(apiUrl)
                    .headers(headers -> headers.addAll(buildHeaders()))
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class);

            // 4. 解析响应
            String responseStr = responseMono.block();
            TongyiQianwenResponse tyResponse = JSON.parseObject(responseStr, TongyiQianwenResponse.class);

            // 5. 校验响应
            if (tyResponse == null || tyResponse.getOutput() == null) {
                response.setSuccess(false);
                response.setMessage("响应为空");
                return response;
            }

            // 6. 处理不同结束原因
            String finishReason = tyResponse.getOutput().getFinish_reason();
            if (!"stop".equals(finishReason)) {
                response.setSuccess(false);
                response.setMessage("回复异常：" + finishReason);
                response.setRequestId(tyResponse.getRequest_id());
                return response;
            }

            // 7. 成功响应
            String answer = tyResponse.getOutput().getText();
            response.setSuccess(true);
            response.setSessionId(context.getSessionId());
            response.setAnswer(answer);
            response.setRequestId(tyResponse.getRequest_id());
            response.setUsage(Map.of(
                    "inputTokens", tyResponse.getUsage().getInput_tokens(),
                    "outputTokens", tyResponse.getUsage().getOutput_tokens(),
                    "totalTokens", tyResponse.getUsage().getTotal_tokens()
            ));

            // 8. 保存助手回复到上下文
            context.addMessage("assistant", answer, tyResponse.getUsage().getOutput_tokens());
            sessionManager.saveSessionContext(context);
            // 保存AI响应
            sessionService.saveMessage(sessionId, "assistant", answer);
            log.info("AI对话完成（非流式），sessionId: {}, 响应长度: {}", sessionId, answer.length());
            return response;
        } catch (Exception e) {
            log.error("非流式聊天异常", e);
            response.setSuccess(false);
            response.setMessage(e.getMessage());
            return response;
        }
    }

    /**
     * 流式聊天（SSE实时返回）
     */
    public Flux<ChatResponse> chatStream(String sessionId, String prompt) {
        log.info("开始AI对话，sessionId: {}, userMessage: {}", sessionId, prompt);

        // 保存用户消息
        sessionService.saveMessage(sessionId, "user", prompt);
        // 1. 获取会话上下文
        SessionContext context = sessionManager.getSessionContext(sessionId);
        if (context == null) {
            context = new SessionContext(sessionId); // 初始化空上下文
            sessionManager.saveSessionContext(context);
        }
        String finalSessionId = context.getSessionId();
        // 2. 构建请求体
        Map<String, Object> requestBody = buildRequestBody(context, prompt, true);
        // 定义原子变量累加完整响应文本
        AtomicReference<String> fullAnswer = new AtomicReference<>("");
        // 3. 流式调用API
        return WebClient.create()
                .post()
                .uri(apiUrl)
                .headers(headers -> headers.addAll(buildHeaders()))
                .bodyValue(requestBody)
                .retrieve()
                // 禁用WebClient的响应缓冲（关键！）
                .bodyToFlux(String.class)
                // 逐个处理通义千问返回的流式片段
                .doOnNext(line -> log.info("通义千问原生片段：{}", line)) // 打印原生片段，验证是否逐行返回
                // 步骤1：先过滤空行（提前剔除无效数据）
                .filter(line -> line != null && !line.trim().isEmpty())
                .scan(new Accumulator(null, ""), (acc, line) -> {
                    // 空行处理：保留原有累加文本，line设为null
                    if (line == null || line.isEmpty()) {
                        return new Accumulator(null, acc.getFullAnswer());
                    }

                    // 解析SSE数据前缀
                    String data = line.startsWith("data: ") ? line.substring(6) : line;
                    // 解析流式片段
                    TongyiQianwenResponse fragment = JSON.parseObject(data, TongyiQianwenResponse.class);
                    // 1. 流结束标识：返回完整响应
                    if ("stop".equals(fragment.getOutput().getFinish_reason())) {
                        return new Accumulator(data, acc.getFullAnswer());
                    }

                    // 解析失败：保留原有累加文本，line设为null
                    if (fragment == null || fragment.getOutput() == null) {
                        return new Accumulator(null, acc.getFullAnswer());
                    }

                    // 正常片段：累加文本
                    String newFullAnswer = acc.getFullAnswer() + fragment.getOutput().getText();
                    // 返回新的累加器（当前行 + 最新累加文本）
                    return new Accumulator(line, newFullAnswer);
                })
                // 步骤3：过滤累加器中line为null的无效数据（替代map里返回null）
                .filter(acc -> acc.getLine() != null)
                .map(acc -> {
                    String line = acc.getLine();
                    String currentFullAnswer = acc.getFullAnswer();
                    ChatResponse response = new ChatResponse();

                    // 空行/解析失败的累加器直接返回null（后续filter过滤）
                    if (line == null) {
                        return null;
                    }

                    // 解析SSE数据前缀
                    String data = line.startsWith("data: ") ? line.substring(6) : line;
                    // 2. 解析流式片段
                    TongyiQianwenResponse fragment = JSON.parseObject(data, TongyiQianwenResponse.class);
                    // 1. 流结束标识：返回完整响应
                    if ("stop".equals(fragment.getOutput().getFinish_reason())) {
                        response.setSuccess(true);
                        response.setSessionId(finalSessionId);
                        response.setDone(true);
                        response.setAnswer(currentFullAnswer); // 完整回答
                        // 保存完整回答到会话
                        sessionService.saveMessage(finalSessionId, "assistant", currentFullAnswer);
                        log.info("AI对话完成，sessionId: {}, 响应长度: {}", sessionId, currentFullAnswer.length());
                        return response;
                    }
                    if (fragment == null || fragment.getOutput() == null) {
                        return null;
                    }

                    // 3. 异常处理（非stop结束）
                    if (fragment.getOutput().getFinish_reason() != null && !"null".equals(fragment.getOutput().getFinish_reason())
                            && !"stop".equals(fragment.getOutput().getFinish_reason())) {
                        response.setSuccess(false);
                        response.setMessage(fragment.getOutput().getFinish_reason());
                        response.setRequestId(fragment.getRequest_id());
                        return response;
                    }

                    // 4. 正常片段：返回单条流式响应
                    response.setSuccess(true);
                    response.setSessionId(finalSessionId);
                    response.setAnswer(fragment.getOutput().getText()); // 单片段文本
                    response.setDone(false);
                    response.setRequestId(fragment.getRequest_id());
                    // 设置token用量
                    response.setUsage(Map.of(
                            "inputTokens", fragment.getUsage().getInput_tokens(),
                            "outputTokens", fragment.getUsage().getOutput_tokens(),
                            "totalTokens", fragment.getUsage().getTotal_tokens()
                    ));
                    return response;
                })
                // 过滤掉null响应（空行/解析失败的情况）
                .filter(res -> res != null);
    }

    /**
     * 保存流式完整回复到上下文
     */
    public ChatResponse saveStreamAnswer(String sessionId, String answer, Integer tokens) {
        ChatResponse response = new ChatResponse();
        try {
            SessionContext context = sessionManager.getSessionContext(sessionId);
            context.addMessage("assistant", answer, tokens);
            sessionManager.saveSessionContext(context);

            response.setSuccess(true);
            response.setSessionId(sessionId);
            response.setMessage("保存成功");
        } catch (Exception e) {
            log.error("保存流式回复失败", e);
            response.setSuccess(false);
            response.setMessage(e.getMessage());
        }
        return response;
    }
}
