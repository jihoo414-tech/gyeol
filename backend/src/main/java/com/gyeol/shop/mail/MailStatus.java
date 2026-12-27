package com.gyeol.shop.mail;

public enum MailStatus {
    /** 처음 보내거나 다시 보내기를 기다리는 중 */
    PENDING,
    SENT,
    /** 더 시도하지 않음. 관리자가 다시 보낼 수 있습니다. */
    FAILED
}
