package com.sgu.busticket.service;

import java.util.List;

// Phân trang trong bộ nhớ: phù hợp quy mô dữ liệu của đồ án, không cần đổi repository sang Pageable
public record PageResult<T>(List<T> items, int page, int totalPages) {

    public static <T> PageResult<T> of(List<T> all, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int totalPages = Math.max(1, (int) Math.ceil(all.size() / (double) pageSize));
        int from = (safePage - 1) * pageSize;
        List<T> items = from >= all.size() ? List.of() : all.subList(from, Math.min(from + pageSize, all.size()));
        return new PageResult<>(items, safePage, totalPages);
    }
}
