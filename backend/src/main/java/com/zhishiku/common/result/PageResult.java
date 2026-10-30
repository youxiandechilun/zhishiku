package com.zhishiku.common.result;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 分页结果
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResult<T> {

    private long total;
    private List<T> rows;

    /**
     * 先查总数，总数为 0 时不再查列表
     */
    public static <T> PageResult<T> of(Supplier<Long> counter, Supplier<List<T>> lister) {
        long total = counter.get();
        return new PageResult<>(total, total == 0 ? List.of() : lister.get());
    }

    public <R> PageResult<R> map(Function<T, R> fn) {
        return new PageResult<>(total, rows.stream().map(fn).toList());
    }
}
