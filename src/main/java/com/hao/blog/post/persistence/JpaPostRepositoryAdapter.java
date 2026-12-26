package com.hao.blog.post.persistence;

import com.hao.blog.post.domain.PageResult;
import com.hao.blog.post.domain.Post;
import com.hao.blog.post.domain.PostRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class JpaPostRepositoryAdapter implements PostRepository {

    private final PostJpaRepository repository;

    public JpaPostRepositoryAdapter(PostJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Post save(Post post) {
        PostEntity postEntity =
                new PostEntity(
                        post.title(),
                        post.content(),
                        post.authorId()
                );

        postEntity.setPublishedAt(post.publishedAt());

        return toDomain(repository.save(postEntity));
    }

    @Override
    public Optional<Post> findById(Long id) {
        return repository.findById(id)
                .map(this::toDomain);
    }

    @Override
    public PageResult<Post> findPublished(int page, int size) {
        Sort newestFirst =
                Sort.by(Sort.Direction.DESC, "publishedAt", "id");

        return toPageResult(
                repository.findByPublishedAtIsNotNull(
                        PageRequest.of(page, size, newestFirst)
                )
        );
    }

    @Override
    public PageResult<Post> findAll(int page, int size) {
        Sort lastChangedFirst =
                Sort.by(Sort.Direction.DESC, "updatedAt", "id");

        return toPageResult(
                repository.findAll(
                        PageRequest.of(page, size, lastChangedFirst)
                )
        );
    }

    @Override
    public Optional<Post> update(
            Long id,
            String title,
            String content,
            Instant publishedAt
    ) {
        return repository.findById(id)
                .map(entity -> {
                    entity.update(title, content);
                    entity.setPublishedAt(publishedAt);

                    // Write now, so the result has the new version and time.
                    repository.flush();

                    return toDomain(entity);
                });
    }

    @Override
    public void delete(Long id) {
        repository.deleteById(id);
    }

    private PageResult<Post> toPageResult(Page<PostEntity> result) {
        List<Post> items = result.getContent()
                .stream()
                .map(this::toDomain)
                .toList();

        return new PageResult<>(
                items,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    private Post toDomain(PostEntity entity) {
        return new Post(
                entity.getId(),
                entity.getTitle(),
                entity.getContent(),
                entity.getAuthorId(),
                entity.getPublishedAt(),
                entity.getUpdatedAt(),
                entity.getVersion()
        );
    }
}
