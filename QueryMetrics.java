package com.intelliquery.model;

public record QueryMetrics(
        int tables,
        int selectedColumns,
        int whereConditions,
        int joins,
        int subqueries,
        int aggregations,
        boolean orderBy,
        boolean limit
) {
}
