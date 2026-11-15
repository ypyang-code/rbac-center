package com.yy.rbac.common;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import java.util.List;

public record PageResp<T>(List<T> records, long total, long page, long size) {

    public static <E, T> PageResp<T> of(Page<E> source, List<T> records) {
        return new PageResp<>(records, source.getTotal(), source.getCurrent(), source.getSize());
    }
}
