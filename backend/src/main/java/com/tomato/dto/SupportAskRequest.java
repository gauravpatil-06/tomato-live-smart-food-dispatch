package com.tomato.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class SupportAskRequest
{
    @NotNull(message = "order_id is required")
    @JsonProperty("order_id")
    private Long orderId;

    @NotBlank(message = "question is required")
    @Size(max = 500, message = "question cannot exceed 500 characters")
    private String question;

    public Long getOrderId()
    {
        return orderId;
    }

    public void setOrderId(Long orderId)
    {
        this.orderId = orderId;
    }

    public String getQuestion()
    {
        return question;
    }

    public void setQuestion(String question)
    {
        this.question = question;
    }
}
