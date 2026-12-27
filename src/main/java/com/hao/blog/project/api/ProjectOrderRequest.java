package com.hao.blog.project.api;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/** @param ids every project, drafts included, in the new order */
public record ProjectOrderRequest(@NotNull List<@NotNull Long> ids) {
}
