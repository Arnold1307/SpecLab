package de.acme.speclab.ai.application;

public record LlmResult<T>(T value, Integer tokensIn, Integer tokensOut) {}
