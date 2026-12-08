package com.example.triplesweb.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "media_nav_meta")
@Getter
@Setter
@NoArgsConstructor
public class MediaNavMeta {
    @Id
    private Integer id;

    @Column(nullable = false)
    private boolean ready;

    /** 비어 있던 기존 영상의 속탭을 기준에 맞춰 한 번 채웠는지. */
    @Column(nullable = false)
    private boolean subsectionsClassified;
}
