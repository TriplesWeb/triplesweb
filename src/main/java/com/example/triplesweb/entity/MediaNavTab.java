package com.example.triplesweb.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "media_nav_tab")
@Getter
@Setter
@NoArgsConstructor
public class MediaNavTab {
    @Id
    @Column(name = "tab_key", nullable = false, length = 32)
    private String tabKey;

    @Column(nullable = false, length = 80)
    private String label;

    @Column(nullable = false, length = 7)
    private String color = "#00F5D4";

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** 속탭 주소 파라미터. 없으면 속탭이 없다. sub, era, shortsCategory 중 하나. */
    @Column(name = "sub_param", length = 32)
    private String subParam;

    @Column(name = "span_class", length = 80)
    private String spanClass;

    @Column(name = "group_label", length = 80)
    private String groupLabel;
}
