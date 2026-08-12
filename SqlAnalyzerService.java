package com.intelliquery.service;

import com.intelliquery.model.AnalysisResult;
import com.intelliquery.model.Issue;
import com.intelliquery.model.QueryMetrics;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class SqlAnalyzerService {

    public AnalysisResult analyze(String rawQuery, String dialect) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return AnalysisResult.error("Please enter a SQL query.");
        }

        String sql = normalize(rawQuery);

        if (!Pattern.compile("^(SELECT|WITH)\\b", Pattern.CASE_INSENSITIVE).matcher(sql).find()) {
            return AnalysisResult.error("Only SELECT and WITH queries are supported in this version.");
        }

        QueryMetrics metrics = extractMetrics(sql);
        List<Issue> issues = new ArrayList<>();
        LinkedHashSet<String> recommendations = new LinkedHashSet<>();

        addRules(sql, metrics, issues, recommendations);

        int score = 100;
        for (Issue issue : issues) {
            score -= switch (issue.severity()) {
                case "HIGH" -> 18;
                case "MEDIUM" -> 10;
                default -> 5;
            };
        }
        score = Math.max(0, Math.min(100, score));

        String risk = score >= 85 ? "LOW" : score >= 65 ? "MEDIUM" : "HIGH";

        int complexityPoints = metrics.tables()
                + metrics.joins() * 2
                + metrics.subqueries() * 3
                + metrics.aggregations()
                + metrics.whereConditions();

        String complexity = complexityPoints <= 3 ? "LOW"
                : complexityPoints <= 7 ? "MEDIUM" : "HIGH";

        if (issues.isEmpty()) {
            recommendations.add("Run EXPLAIN/EXPLAIN ANALYZE on the target database before production.");
            recommendations.add("Verify indexes using actual workload and table statistics.");
        }

        String optimized = createSafeOptimization(sql, issues);

        return new AnalysisResult(
                true, "Query analyzed successfully.", score, risk, complexity,
                issues, new ArrayList<>(recommendations), optimized, metrics
        );
    }

    private String normalize(String query) {
        String sql = query.replaceAll("(?s)/\\*.*?\\*/", " ");
        sql = sql.replaceAll("(?m)--.*$", " ");
        return sql.replaceAll("\\s+", " ").trim();
    }

    private QueryMetrics extractMetrics(String sql) {
        int tables = uniqueTableCount(sql);

        Matcher selectMatcher = Pattern.compile(
                "SELECT\\s+(.*?)\\s+FROM\\b", Pattern.CASE_INSENSITIVE
        ).matcher(sql);

        int selectedColumns = 0;
        if (selectMatcher.find()) {
            String selected = selectMatcher.group(1).trim();
            selectedColumns = selected.equals("*")
                    ? -1
                    : (int) Arrays.stream(selected.split(","))
                    .filter(s -> !s.isBlank()).count();
        }

        int whereConditions = 0;
        Matcher where = Pattern.compile(
                "\\bWHERE\\b(.*?)(?:\\bGROUP\\s+BY\\b|\\bORDER\\s+BY\\b|\\bLIMIT\\b|$)",
                Pattern.CASE_INSENSITIVE
        ).matcher(sql);

        if (where.find()) {
            whereConditions = countWord(where.group(1), "AND")
                    + countWord(where.group(1), "OR") + 1;
        }

        int joins = countRegex(sql,
                "\\b(?:INNER\\s+|LEFT\\s+|RIGHT\\s+|FULL\\s+|CROSS\\s+)?JOIN\\b");

        int selectCount = countRegex(sql, "\\bSELECT\\b");
        int subqueries = Math.max(0, selectCount - 1);

        int aggregations = countRegex(sql,
                "\\b(?:COUNT|SUM|AVG|MIN|MAX)\\s*\\(");

        boolean orderBy = Pattern.compile("\\bORDER\\s+BY\\b",
                Pattern.CASE_INSENSITIVE).matcher(sql).find();

        boolean limit = Pattern.compile("\\bLIMIT\\b",
                Pattern.CASE_INSENSITIVE).matcher(sql).find();

        return new QueryMetrics(
                tables, selectedColumns, whereConditions, joins,
                subqueries, aggregations, orderBy, limit
        );
    }

    private void addRules(
            String sql,
            QueryMetrics metrics,
            List<Issue> issues,
            Set<String> recommendations
    ) {
        if (Pattern.compile("\\bSELECT\\s+\\*", Pattern.CASE_INSENSITIVE).matcher(sql).find()) {
            issues.add(new Issue(
                    "SELECT_STAR", "MEDIUM", "SELECT * detected",
                    "Fetching every column can increase I/O, network transfer and memory usage."
            ));
            recommendations.add("Select only the columns required by the application.");
        }

        if (metrics.subqueries() > 0) {
            issues.add(new Issue(
                    "SUBQUERY", "MEDIUM", "Subquery detected",
                    "A nested SELECT may become expensive depending on data volume and optimizer behavior."
            ));
            recommendations.add("Compare the subquery with an equivalent JOIN and inspect the execution plan.");
        }

        if (metrics.joins() >= 2) {
            issues.add(new Issue(
                    "MULTI_JOIN", "LOW", "Multiple JOINs detected",
                    "The query contains " + metrics.joins() + " JOIN operations."
            ));
            recommendations.add("Verify join predicates and indexes on the columns used by joins.");
        }

        Matcher where = Pattern.compile(
                "\\bWHERE\\b(.*?)(?:\\bGROUP\\s+BY\\b|\\bORDER\\s+BY\\b|\\bLIMIT\\b|$)",
                Pattern.CASE_INSENSITIVE
        ).matcher(sql);

        if (where.find() && Pattern.compile("\\b(OR|LIKE)\\b",
                Pattern.CASE_INSENSITIVE).matcher(where.group(1)).find()) {
            issues.add(new Issue(
                    "FILTER_PATTERN", "MEDIUM", "Potentially expensive filter pattern",
                    "OR/LIKE predicates may reduce index efficiency depending on the expression."
            ));
            recommendations.add("Check the execution plan and consider appropriate indexes or query rewrites.");
        }

        if (metrics.orderBy() && !metrics.limit()) {
            issues.add(new Issue(
                    "ORDER_WITHOUT_LIMIT", "LOW", "ORDER BY without LIMIT",
                    "Sorting a large result set can require significant CPU and memory."
            ));
            recommendations.add("If only the first page/results are needed, add a suitable LIMIT.");
        }

        if (metrics.whereConditions() >= 4) {
            issues.add(new Issue(
                    "COMPLEX_FILTER", "LOW", "Complex WHERE clause",
                    "The query contains approximately " + metrics.whereConditions() + " filter conditions."
            ));
            recommendations.add("Review predicates and verify indexes for selective filter columns.");
        }

        if (metrics.aggregations() > 0
                && !Pattern.compile("\\bGROUP\\s+BY\\b", Pattern.CASE_INSENSITIVE)
                .matcher(sql).find()) {
            issues.add(new Issue(
                    "AGGREGATE_NO_GROUP", "LOW", "Aggregation without GROUP BY",
                    "This can be valid, but confirm that a single aggregate result is intended."
            ));
            recommendations.add("Confirm whether the aggregate should be grouped by a business dimension.");
        }
    }

    private String createSafeOptimization(String sql, List<Issue> issues) {
        boolean selectStar = issues.stream().anyMatch(i -> i.code().equals("SELECT_STAR"));
        if (!selectStar) return null;

        Matcher m = Pattern.compile("^SELECT\\s+\\*\\s+FROM\\s+([`\\w.]+)",
                Pattern.CASE_INSENSITIVE).matcher(sql);

        if (!m.find()) return null;

        return sql.replaceFirst("(?i)SELECT\\s+\\*",
                "SELECT /* choose required columns */");
    }

    private int uniqueTableCount(String sql) {
        Matcher m = Pattern.compile(
                "\\b(?:FROM|JOIN)\\s+([`\\w.]+)",
                Pattern.CASE_INSENSITIVE
        ).matcher(sql);

        Set<String> tables = new HashSet<>();
        while (m.find()) tables.add(m.group(1).toLowerCase());
        return tables.size();
    }

    private int countRegex(String text, String regex) {
        Matcher m = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(text);
        int count = 0;
        while (m.find()) count++;
        return count;
    }

    private int countWord(String text, String word) {
        return countRegex(text, "\\b" + word + "\\b");
    }
}
