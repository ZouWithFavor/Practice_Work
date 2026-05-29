package com.fakenews.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "result_explain_node")
@TableName("result_explain_node")
public class ResultExplainNodeEntity {

    public ResultExplainNodeEntity() {
    }

    @TableId(type = IdType.AUTO)
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "result_id", nullable = false)
    private Long resultId;

    @Column(name = "post_id")
    private Long postId;

    @Column(name = "screen_name", length = 100)
    private String screenName;

    @Column(name = "post_preview", length = 500)
    private String postPreview;

    @Column(name = "attention_score", precision = 16, scale = 8)
    private BigDecimal attentionScore;

    @Column(name = "path_length")
    private Integer pathLength;

    @Column(name = "rank_no")
    private Integer rankNo;

    @Column(name = "projection_x", precision = 16, scale = 8)
    private BigDecimal projectionX;

    @Column(name = "projection_y", precision = 16, scale = 8)
    private BigDecimal projectionY;

    @TableField("is_top_node")
    @Column(name = "is_top_node", nullable = false)
    private Boolean topNode;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (topNode == null) {
            topNode = Boolean.FALSE;
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public void setResultId(Long resultId) {
        this.resultId = resultId;
    }

    public Long getResultId() {
        return resultId;
    }

    public void setPostId(Long postId) {
        this.postId = postId;
    }

    public Long getPostId() {
        return postId;
    }

    public void setScreenName(String screenName) {
        this.screenName = screenName;
    }

    public String getScreenName() {
        return screenName;
    }

    public void setPostPreview(String postPreview) {
        this.postPreview = postPreview;
    }

    public String getPostPreview() {
        return postPreview;
    }

    public void setAttentionScore(BigDecimal attentionScore) {
        this.attentionScore = attentionScore;
    }

    public BigDecimal getAttentionScore() {
        return attentionScore;
    }

    public void setPathLength(Integer pathLength) {
        this.pathLength = pathLength;
    }

    public Integer getPathLength() {
        return pathLength;
    }

    public void setRankNo(Integer rankNo) {
        this.rankNo = rankNo;
    }

    public Integer getRankNo() {
        return rankNo;
    }

    public void setProjectionX(BigDecimal projectionX) {
        this.projectionX = projectionX;
    }

    public BigDecimal getProjectionX() {
        return projectionX;
    }

    public void setProjectionY(BigDecimal projectionY) {
        this.projectionY = projectionY;
    }

    public BigDecimal getProjectionY() {
        return projectionY;
    }

    public void setTopNode(Boolean topNode) {
        this.topNode = topNode;
    }

    public Boolean getTopNode() {
        return topNode;
    }
}
