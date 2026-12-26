package com.hao.blog.post.api;

import com.hao.blog.post.application.PostAccessDeniedException;
import com.hao.blog.post.application.PostChange;
import com.hao.blog.post.application.PostNotFoundException;
import com.hao.blog.post.application.PostService;
import com.hao.blog.post.application.PostView;
import com.hao.blog.post.domain.PageResult;
import com.hao.blog.post.domain.Post;
import com.hao.blog.user.domain.UserRole;
import com.hao.blog.user.security.AuthenticatedUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.test.context.TestSecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

import static com.hao.blog.testsupport.TestPosts.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PostController.class)
@Import(PostControllerTest.SecurityMvcTestConfig.class)
public class PostControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PostService postService;

    private static final Long OWNER_ID = 42L;
    private static final Long OTHER_USER_ID = 99L;

    private static final AuthenticatedUser OWNER =
            new AuthenticatedUser(
                    OWNER_ID,
                    "owner@example.com",
                    "unused-hash",
                    UserRole.USER
            );

    private static final AuthenticatedUser NON_OWNER =
            new AuthenticatedUser(
                    OTHER_USER_ID,
                    "other@example.com",
                    "unused-hash",
                    UserRole.USER
            );

    private static final AuthenticatedUser ADMIN =
            new AuthenticatedUser(
                    OTHER_USER_ID,
                    "admin@example.com",
                    "unused-hash",
                    UserRole.ADMIN
            );

    @Test
    void createPost_validRequest_returns201WithCreatedPost() throws Exception {
        authenticateAs(OWNER);

        Post createdPost = published(
                1L,
                "Learning Spring",
                "My first post",
                OWNER_ID
        );

        when(postService.createPost(
                "Learning Spring",
                "My first post",
                true,
                OWNER_ID
        )).thenReturn(createdPost);

        mockMvc.perform(
                        post("/posts")
                                .with(testSecurityContext())
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                    {
                                        "title": "Learning Spring",
                                        "content": "My first post"
                                    }
                                    """)
                )
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/posts/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.title").value("Learning Spring"))
                .andExpect(jsonPath("$.content").value("My first post"));

        verify(postService).createPost(
                "Learning Spring",
                "My first post",
                true,
                OWNER_ID
        );
    }

    @Test
    void createPost_blankFields_returns400WithValidationErrors() throws Exception{

        //act + assert
        mockMvc.perform(
            post("/posts")
                    .with(user(OWNER))
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {
                                "title": "",
                                "content": ""
                            }
                            """
                    )
        )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.title").value("must not be blank"))
                .andExpect(jsonPath("$.errors.content").value("must not be blank"));

        verifyNoInteractions(postService);
    }

    @Test
    void getPost_existingId_returns200WithPost() throws Exception{
        //Arrange
        PostView post = new PostView(
                1L,
                "Title",
                "Content",
                10L,
                PUBLISHED_AT,
                UPDATED_AT,
                VERSION
        );

        when(postService.getPost(1L))
                .thenReturn(post);

        //Act + Assert
        mockMvc.perform(
                get("/posts/{id}", 1L)
                        .accept(MediaType.APPLICATION_JSON)
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.title").value("Title"))
                .andExpect(jsonPath("$.content").value("Content"))
                .andExpect(jsonPath("$.publishedAt")
                        .value("2026-01-02T03:04:05Z"))
                .andExpect(jsonPath("$.updatedAt")
                        .value("2026-02-03T04:05:06Z"))
                .andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.authorId").doesNotExist());

        verify(postService).getPost(1L);
    }

    @Test
    void getPost_missingId_returns404WithErrorResponse() throws Exception {
        // Arrange
        when(postService.getPost(999L))
                .thenThrow(new PostNotFoundException(999L));

        // Act + Assert
        mockMvc.perform(
                        get("/posts/{id}", 999L)
                                .accept(MediaType.APPLICATION_JSON)
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("POST_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Post not found: 999"));

        verify(postService).getPost(999L);
    }

    @Test
    void findAll_validRequest_return200() throws Exception {
        // Arrange
        PageResult<Post> result = new PageResult<>(
                List.of(
                        published(5L, "Post 5", "Content 5", OWNER_ID),
                        published(4L, "Post 4", "Content 4", OWNER_ID)
                ),
                0,
                2,
                5,
                3
        );

        when(postService.findPublished(0, 2))
                .thenReturn(result);

        //Act + Assert
        mockMvc.perform(get("/posts")
                .param("page", "0")
                .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.items[0].id").value(5))
                .andExpect(jsonPath("$.items[0].title").value("Post 5"))
                .andExpect(jsonPath("$.items[1].id").value(4));

        verify(postService).findPublished(0, 2);
    }

    @Test
    void findAll_sizeAboveMaximum_returns400AndDoesNotCallService() throws Exception {
        mockMvc.perform(get("/posts")
                        .param("page", "0")
                        .param("size", "101"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(postService);
    }

    @Test
    void findAll_withoutPaginationParameters_usesDefaults() throws Exception {
        PageResult<Post> result = new PageResult<>(
                List.of(),
                0,
                20,
                0,
                0
        );

        when(postService.findPublished(0, 20))
                .thenReturn(result);

        mockMvc.perform(get("/posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20));

        verify(postService).findPublished(0, 20);
    }

    @Test
    void findAll_pageBelowMinimum_returns400AndDoesNotCallService() throws Exception {
        mockMvc.perform(get("/posts")
                        .param("page", "-1")
                        .param("size", "20"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(postService);
    }

    @Test
    void updatePost_blankTitle_returns400AndDoesNotCallService() throws Exception {
        mockMvc.perform(put("/posts/1")
                        .with(user(OWNER))
                        .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                        "title": "    ",
                        "content": "New content"
                        }
                        """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(postService);
    }

    @Test
    void updatePost_missingPost_return404() throws Exception {
        authenticateAs(OWNER);

        when(postService.updatePost(
                999L,
                new PostChange("Changed", "New content", null, null),
                OWNER_ID,
                UserRole.USER
        )).thenThrow(new PostNotFoundException(999L));

        mockMvc.perform(
                        put("/posts/999")
                                .with(testSecurityContext())
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                    {
                                        "title": "Changed",
                                        "content": "New content"
                                    }
                                    """)
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));

        verify(postService).updatePost(
                999L,
                new PostChange("Changed", "New content", null, null),
                OWNER_ID,
                UserRole.USER
        );
    }

    @Test
    void updatePost_authenticatedOwner_returnsUpdatedPost()
            throws Exception {

        authenticateAs(OWNER);

        Post updatedPost = published(
                1L,
                "Changed",
                "New content",
                OWNER_ID
        );

        when(postService.updatePost(
                1L,
                new PostChange("Changed", "New content", null, null),
                OWNER_ID,
                UserRole.USER
        )).thenReturn(updatedPost);

        mockMvc.perform(
                        put("/posts/{id}", 1L)
                                .with(testSecurityContext())
                                .with(csrf())
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content("""
                                    {
                                        "title": "Changed",
                                        "content": "New content"
                                    }
                                    """)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id")
                        .value(1))
                .andExpect(jsonPath("$.title")
                        .value("Changed"))
                .andExpect(jsonPath("$.content")
                        .value("New content"));

        verify(postService).updatePost(
                1L,
                new PostChange("Changed", "New content", null, null),
                OWNER_ID,
                UserRole.USER
        );
    }

    @Test
    void updatePost_authenticatedNonOwner_returnsForbidden()
            throws Exception {

        authenticateAs(NON_OWNER);

        when(postService.updatePost(
                1L,
                new PostChange("Changed", "New content", null, null),
                OTHER_USER_ID,
                UserRole.USER
        )).thenThrow(new PostAccessDeniedException());

        mockMvc.perform(
                        put("/posts/{id}", 1L)
                                .with(testSecurityContext())
                                .with(csrf())
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content("""
                                    {
                                        "title": "Changed",
                                        "content": "New content"
                                    }
                                    """)
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code")
                        .value("POST_ACCESS_DENIED"))
                .andExpect(jsonPath("$.message")
                        .value("Post access denied"));

        verify(postService).updatePost(
                1L,
                new PostChange("Changed", "New content", null, null),
                OTHER_USER_ID,
                UserRole.USER
        );
    }

    @Test
    void updatePost_authenticatedAdmin_forwardsAdminIdentity()
            throws Exception {

        authenticateAs(ADMIN);

        Post updatedPost = published(
                1L,
                "Admin changed title",
                "Admin changed content",
                OWNER_ID
        );

        when(postService.updatePost(
                1L,
                new PostChange("Admin changed title", "Admin changed content", null, null),
                OTHER_USER_ID,
                UserRole.ADMIN
        )).thenReturn(updatedPost);

        mockMvc.perform(
                        put("/posts/{id}", 1L)
                                .with(testSecurityContext())
                                .with(csrf())
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content("""
                                    {
                                        "title": "Admin changed title",
                                        "content": "Admin changed content"
                                    }
                                    """)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id")
                        .value(1))
                .andExpect(jsonPath("$.title")
                        .value("Admin changed title"))
                .andExpect(jsonPath("$.content")
                        .value("Admin changed content"));

        verify(postService).updatePost(
                1L,
                new PostChange("Admin changed title", "Admin changed content", null, null),
                OTHER_USER_ID,
                UserRole.ADMIN
        );
    }

    @TestConfiguration
    static class SecurityMvcTestConfig implements WebMvcConfigurer {

        @Override
        public void addArgumentResolvers(
                List<HandlerMethodArgumentResolver> resolvers
        ) {
            resolvers.add(
                    new AuthenticationPrincipalArgumentResolver()
            );
        }
    }

    private void authenticateAs(
            AuthenticatedUser user
    ) {
        var authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        user,
                        null,
                        user.getAuthorities()
                );

        TestSecurityContextHolder.setAuthentication(
                authentication
        );
    }

    @AfterEach
    void clearSecurityContext() {
        TestSecurityContextHolder.clearContext();
    }
}
