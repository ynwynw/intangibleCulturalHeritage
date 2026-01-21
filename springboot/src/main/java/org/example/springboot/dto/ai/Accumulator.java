package org.example.springboot.dto.ai;

/**
 * @Author: Ynw
 * @Date: 2025/12/22/21:19
 * @Description:
 */
public class Accumulator {
    private String line;
    private String fullAnswer;

    public String getLine() {
        return line;
    }

    public void setLine(String line) {
        this.line = line;
    }

    public String getFullAnswer() {
        return fullAnswer;
    }

    public void setFullAnswer(String fullAnswer) {
        this.fullAnswer = fullAnswer;
    }

    public Accumulator(String line, String fullAnswer) {
        this.line = line;
        this.fullAnswer = fullAnswer;
    }
}
