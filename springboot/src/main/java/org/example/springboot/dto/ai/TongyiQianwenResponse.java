package org.example.springboot.dto.ai;

/**
 * @Author: Ynw
 * @Date: 2025/12/22/20:40
 * @Description:
 */
public class TongyiQianwenResponse {
    private Output output;
    private Usage usage;
    private String request_id;


    public static class Output {
        private String finish_reason;
        private String text;

        public String getFinish_reason() {
            return finish_reason;
        }

        public void setFinish_reason(String finish_reason) {
            this.finish_reason = finish_reason;
        }

        public String getText() {
            return text;
        }

        public void setText(String text) {
            this.text = text;
        }
    }


    public static class Usage {
        private Integer input_tokens;
        private Integer output_tokens;
        private PromptTokensDetails prompt_tokens_details;
        private Integer total_tokens;


        public static class PromptTokensDetails {
            private Integer cached_tokens;
        }

        public Integer getInput_tokens() {
            return input_tokens;
        }

        public void setInput_tokens(Integer input_tokens) {
            this.input_tokens = input_tokens;
        }

        public Integer getOutput_tokens() {
            return output_tokens;
        }

        public void setOutput_tokens(Integer output_tokens) {
            this.output_tokens = output_tokens;
        }

        public PromptTokensDetails getPrompt_tokens_details() {
            return prompt_tokens_details;
        }

        public void setPrompt_tokens_details(PromptTokensDetails prompt_tokens_details) {
            this.prompt_tokens_details = prompt_tokens_details;
        }

        public Integer getTotal_tokens() {
            return total_tokens;
        }

        public void setTotal_tokens(Integer total_tokens) {
            this.total_tokens = total_tokens;
        }
    }

    public Output getOutput() {
        return output;
    }

    public void setOutput(Output output) {
        this.output = output;
    }

    public Usage getUsage() {
        return usage;
    }

    public void setUsage(Usage usage) {
        this.usage = usage;
    }

    public String getRequest_id() {
        return request_id;
    }

    public void setRequest_id(String request_id) {
        this.request_id = request_id;
    }
}
