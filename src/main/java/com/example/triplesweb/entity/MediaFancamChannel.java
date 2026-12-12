package com.example.triplesweb.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** fancam 또는 팬캠을 올린 적이 있어 자동 수집에서 뺀 채널. */
@Entity
@Table(name = "media_fancam_channel")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class MediaFancamChannel {
    @Id
    @Column(length = 64)
    private String channelId;
}
