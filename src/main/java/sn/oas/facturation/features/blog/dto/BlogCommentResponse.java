package sn.oas.facturation.features.blog.dto;

import java.time.LocalDateTime;

import sn.oas.facturation.features.blog.data.entity.BlogComment;

public record BlogCommentResponse(
        Long id,
        String content,
        String authorName,
        boolean admin,
        int likes,
        int dislikes,
        Long parentId,
        LocalDateTime dateCreation) {

    public static BlogCommentResponse from(BlogComment comment) {
        return new BlogCommentResponse(
                comment.getId(),
                comment.getContent(),
                comment.getAuthorName(),
                comment.isAdmin(),
                comment.getLikes(),
                comment.getDislikes(),
                comment.getParent() == null ? null : comment.getParent().getId(),
                comment.getDateCreation());
    }
}
