package com.bilimini.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "video")
public class Video {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private VideoCategory category;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    private String videoUrl;

    /** 原始上传文件，保留用于重试转码。 */
    private String sourceUrl;

    /** 转码后的播放地址，未启用媒体处理时等于原始地址。 */
    private String playUrl;

    /** 0待处理，1处理中，2已就绪，3处理失败。 */
    @Column(nullable = false, columnDefinition = "integer not null default 0")
    private Integer mediaStatus = 0;

    @Column(length = 500)
    private String mediaError;

    private String coverUrl;
    private Integer duration = 0;
    private Long viewCount = 0L;
    private Long likeCount = 0L;
    private Long favoriteCount = 0L;
    private Long commentCount = 0L;
    private Integer status = 1;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "video_tag_relation",
            joinColumns = @JoinColumn(name = "video_id"),
            inverseJoinColumns = @JoinColumn(name = "tag_id"))
    private Set<VideoTag> tags = new HashSet<>();

    @Column(nullable = false, updatable = false)
    private LocalDateTime createTime;

    @Column(nullable = false)
    private LocalDateTime updateTime;

    @PrePersist
    void onCreate() {
        createTime = LocalDateTime.now();
        updateTime = createTime;
    }

    @PreUpdate
    void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}

