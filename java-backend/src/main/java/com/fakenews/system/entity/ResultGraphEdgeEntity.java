package com.fakenews.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "result_graph_edge")
@TableName("result_graph_edge")
public class ResultGraphEdgeEntity {

    public ResultGraphEdgeEntity() {
    }

    @TableId(type = IdType.AUTO)
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "result_id", nullable = false)
    private Long resultId;

    @Column(name = "from_post_id")
    private Long fromPostId;

    @Column(name = "to_post_id")
    private Long toPostId;

    @Column(name = "from_screen_name", length = 100)
    private String fromScreenName;

    @Column(name = "to_screen_name", length = 100)
    private String toScreenName;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public void setResultId(Long resultId) {
        this.resultId = resultId;
    }

    public void setFromPostId(Long fromPostId) {
        this.fromPostId = fromPostId;
    }

    public void setToPostId(Long toPostId) {
        this.toPostId = toPostId;
    }

    public void setFromScreenName(String fromScreenName) {
        this.fromScreenName = fromScreenName;
    }

    public void setToScreenName(String toScreenName) {
        this.toScreenName = toScreenName;
    }
}
