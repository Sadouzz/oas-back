package sn.oas.facturation.features.blog.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import sn.oas.facturation.features.blog.data.entity.BlogPost;
import sn.oas.facturation.features.blog.dto.BlogPostListResponse;

import java.util.List;

@Repository
public interface BlogPostRepository extends JpaRepository<BlogPost, Long> {
    @Query("select new sn.oas.facturation.features.blog.dto.BlogPostListResponse(" +
            "p.id, p.title, p.metaDescription, p.datePublication, p.description, p.images, " +
            "p.category, p.readTime, p.featured, count(c.id)) " +
            "from BlogPost p left join p.comments c " +
            "group by p.id, p.title, p.metaDescription, p.datePublication, p.description, " +
            "p.images, p.category, p.readTime, p.featured order by p.id")
    List<BlogPostListResponse> findAllListResponses();

}
