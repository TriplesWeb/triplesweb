package com.example.triplesweb.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "media_nav_subsection")
@Getter
@Setter
@NoArgsConstructor
public class MediaNavSubsection {
    @EmbeddedId
    private MediaNavSubsectionId id;

    @Column(nullable = false, length = 80)
    private String label;

    @Column(nullable = false, length = 7)
    private String color = "#00F5D4";

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;
}
