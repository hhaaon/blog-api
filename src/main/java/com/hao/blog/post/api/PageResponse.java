package com.hao.blog.post.api;

import com.hao.blog.post.domain.PageResult;
import com.hao.blog.post.domain.Post;

import java.util.List;

public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    static PageResponse<PostResponse> of(PageResult<Post> result) {
        return new PageResponse<>(
                result.items()
                        .stream()
                        .map(PostResponse::from)
                        .toList(),
                result.page(),
                result.size(),
                result.totalElements(),
                result.totalPages()
        );
    }
}
