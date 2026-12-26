package com.hao.blog.post.api;

import com.hao.blog.post.application.PostChange;
import com.hao.blog.post.application.PostService;
import com.hao.blog.post.domain.Post;
import com.hao.blog.user.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
public class PostController {

    private final PostService postService;

    public PostController(
            PostService postService
    ) {
        this.postService = postService;
    }

    @PostMapping("/posts")
    public ResponseEntity<PostResponse> create(
            @Valid @RequestBody CreatePostRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        Post createdPost = postService.createPost(
                request.title(),
                request.content(),
                !Boolean.FALSE.equals(request.published()),
                principal.id()
        );

        URI location = URI.create("/posts/" + createdPost.id());

        return ResponseEntity
                .created(location)
                .body(PostResponse.from(createdPost));
    }

    @GetMapping("/posts/{id}")
    public PostResponse getPost(@PathVariable Long id) {
        return PostResponse.from(postService.getPost(id));
    }

    @GetMapping("/posts")
    public PageResponse<PostResponse> findPublished(
            @RequestParam(defaultValue = "0")
            @Min(0)
            int page,

            @RequestParam(defaultValue = "20")
            @Min(1)
            @Max(100)
            int size
    ) {
        return PageResponse.of(postService.findPublished(page, size));
    }

    /** Drafts too, so SecurityConfig lets only admins in here. */
    @GetMapping("/admin/posts")
    public PageResponse<PostResponse> findAll(
            @RequestParam(defaultValue = "0")
            @Min(0)
            int page,

            @RequestParam(defaultValue = "20")
            @Min(1)
            @Max(100)
            int size
    ) {
        return PageResponse.of(postService.findAll(page, size));
    }

    @PutMapping("/posts/{id}")
    public PostResponse updatePost(
            @PathVariable Long id,
            @Valid @RequestBody UpdatePostRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        Post updatedPost = postService.updatePost(
                id,
                new PostChange(
                        request.title(),
                        request.content(),
                        request.published(),
                        request.version()
                ),
                principal.id(),
                principal.role()
        );

        return PostResponse.from(updatedPost);
    }

    @DeleteMapping("/posts/{id}")
    public ResponseEntity<Void> deletePost(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        postService.deletePost(id, principal.id(), principal.role());

        return ResponseEntity.noContent().build();
    }
}
