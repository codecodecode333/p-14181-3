package com.back.domain.post.post.entity;

import com.back.domain.member.member.entity.Member;
import com.back.domain.post.postComment.entity.PostComment;
import com.back.global.exception.ServiceException;
import com.back.global.jpa.entity.BaseEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static jakarta.persistence.CascadeType.PERSIST;
import static jakarta.persistence.CascadeType.REMOVE;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Getter
@NoArgsConstructor
public class Post extends BaseEntity {
    @ManyToOne(fetch = LAZY)
    private Member author;
    private String title;
    private String content;

    @OneToMany(mappedBy = "post", cascade = {PERSIST, REMOVE}, orphanRemoval = true)
    private final List<PostComment> comments = new ArrayList<>();

    public Post(Member author, String title, String content) {
        this.author = author;
        this.title = title;
        this.content = content;
    }

    public void modify(String title, String content) {
        this.title = title;
        this.content = content;
    }

    public PostComment addComment(Member author, String content) {
        PostComment postComment = new PostComment(author, this, content);
        comments.add(postComment);

        return postComment;
    }

    public Optional<PostComment> findCommentById(int id) {
        return comments
                .stream()
                .filter(comment -> comment.getId() == id)
                .findFirst();
    }

    public boolean deleteComment(PostComment postComment) {
        if (postComment == null) return false;

        return comments.remove(postComment);
    }

    // 인가: "이 사람이 이 글을 수정/삭제해도 되나?"는 글에 대한 규칙이므로 글이 직접 판단한다.
    // check~ = 안 되면 예외를 던지는 메서드. (true/false를 돌려주는 can~과 구분)
    // author는 LAZY 대역(프록시)일 수 있어서 equals 대신 회원 id끼리 비교한다. (getId()는 대역도 정확히 알려준다)
    // 403-1 수정 / 403-2 삭제: 응답 코드만 보고도 어떤 실패인지 구분된다.
    // 엔티티는 자기 id를 알고 있으므로 메시지에 "몇 번 글"인지 바로 넣을 수 있다.
    public void checkActorCanModify(Member actor) {
        if (author.getId() != actor.getId())
            throw new ServiceException("403-1", "%d번 글 수정 권한이 없습니다.".formatted(getId()));
    }

    public void checkActorCanDelete(Member actor) {
        if (author.getId() != actor.getId())
            throw new ServiceException("403-2", "%d번 글 삭제 권한이 없습니다.".formatted(getId()));
    }
}