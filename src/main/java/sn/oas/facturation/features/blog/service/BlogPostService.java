package sn.oas.facturation.features.blog.service;

import sn.oas.facturation.features.blog.data.entity.BlogComment;
import sn.oas.facturation.features.blog.data.entity.BlogPost;
import sn.oas.facturation.features.blog.data.enums.ReactionType;
import sn.oas.facturation.features.blog.dto.BlogCommentRequest;
import sn.oas.facturation.features.blog.dto.BlogPostRequest;
import sn.oas.facturation.features.blog.dto.BlogPostListResponse;

import java.util.List;

public interface BlogPostService {
    BlogPost createPost(BlogPostRequest request);

    BlogPost updatePost(Long id, BlogPostRequest request);

    void deletePost(Long id);

    List<BlogPostListResponse> getAllPosts();

    long getCommentCount(Long postId);

    BlogPost getPostById(Long id);

    BlogComment addComment(Long postId, BlogCommentRequest request);

    BlogComment replyToComment(Long commentId, BlogCommentRequest request);

    BlogComment reactToComment(Long commentId, ReactionType reactionType);
}
