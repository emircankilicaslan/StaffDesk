package com.staffdesk.service;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import java.util.Locale;

/** Arama kalıbı yardımcıları: LIKE joker karakterleri kullanıcı girdisinde düz metin sayılır. */
final class SearchSupport {

    static final char ESCAPE = '\\';
    static final int MAX_LENGTH = 100;

    private SearchSupport() {}

    /** Boş girdi için null; aksi halde küçük harfe çevrilmiş, kaçışlı ve %...% sarmalı kalıp. */
    static String pattern(String q) {
        if (q == null || q.isBlank()) {
            return null;
        }
        String t = q.strip();
        if (t.length() > MAX_LENGTH) {
            t = t.substring(0, MAX_LENGTH);
        }
        return "%" + foldText(t)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    /** Birleştirici nokta (U+0307): "İ" Java'da küçük harfe "i" + nokta olarak çevrilir, PostgreSQL'de yalnızca "i". */
    private static final String COMBINING_DOT = "\u0307";

    /** Aramada iki tarafın aynı biçime gelmesi için küçük harfe çevirir, "İ"nin bıraktığı noktayı atar ve noktasız "ı"yı "i" sayar (YILMAZ ile Yılmaz eşleşsin). */
    static String foldText(String s) {
        return s.toLowerCase(Locale.ROOT).replace(COMBINING_DOT, "").replace('ı', 'i');
    }

    /** foldText'in veritabanı karşılığı: lower() sonrası birleştirici nokta atılır (H2'de "İ" noktalı kalır, PostgreSQL'de kalmaz) ve "ı" "i" olur. */
    static Expression<String> fold(CriteriaBuilder cb, Expression<String> column) {
        Expression<String> noDot = cb.function("replace", String.class, cb.lower(column), cb.literal(COMBINING_DOT), cb.literal(""));
        return cb.function("replace", String.class, noDot, cb.literal("ı"), cb.literal("i"));
    }
}
