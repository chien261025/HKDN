package com.wms.module.smartquery.text2sql;

import com.wms.common.exception.BusinessException;
import com.wms.common.exception.ErrorCode;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Limit;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.WithItem;
import net.sf.jsqlparser.util.TablesNamesFinder;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Bộ kiểm duyệt ngữ pháp AST (JSqlParser) bảo vệ Cơ sở dữ liệu trước các câu lệnh SQL do AI sinh ra.
 */
@Component
public class SqlAstSanitizer {

    private static final Pattern FORBIDDEN_WORDS = Pattern.compile(
            "\\b(DROP|DELETE|UPDATE|INSERT|TRUNCATE|ALTER|GRANT|REVOKE|EXEC|CREATE)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Set<String> DEFAULT_ALLOWED_VIEWS = Set.of("v_stock_summary", "v_expiring_batches");
    private static final long MAX_LIMIT = 100L;

    public String sanitizeAndEnforceLimit(String rawSql) {
        return sanitizeAndValidateTables(rawSql, null);
    }

    public String sanitizeAndValidateTables(String rawSql, Set<String> allowedTables) {
        if (rawSql == null || rawSql.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Câu truy vấn SQL không được để trống");
        }
        if (FORBIDDEN_WORDS.matcher(rawSql).find()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Cảnh báo bảo mật: Phát hiện câu lệnh thao tác ghi/xóa cơ sở dữ liệu!");
        }
        try {
            Statement statement = CCJSqlParserUtil.parse(rawSql);
            if (!(statement instanceof Select select)) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "Trợ lý AI chỉ được phép thực hiện câu lệnh SELECT!");
            }

            if (allowedTables != null && !allowedTables.isEmpty()) {
                Set<String> cteNames = new HashSet<>();
                if (select.getWithItemsList() != null) {
                    for (WithItem wi : select.getWithItemsList()) {
                        if (wi.getAlias() != null && wi.getAlias().getName() != null) {
                            cteNames.add(wi.getAlias().getName().toLowerCase(Locale.ROOT));
                        }
                    }
                }
                TablesNamesFinder finder = new TablesNamesFinder();
                List<String> referencedTables = finder.getTableList(statement);
                if (referencedTables.isEmpty()) {
                    throw new BusinessException(ErrorCode.FORBIDDEN, "Truy vấn AI bắt buộc phải đọc từ View kho được phép!");
                }
                for (String rawTable : referencedTables) {
                    String clean = rawTable.replace("`", "").toLowerCase(Locale.ROOT);
                    if (clean.startsWith("wms_db.")) {
                        clean = clean.substring("wms_db.".length());
                    }
                    if (!allowedTables.contains(clean) && !cteNames.contains(clean)) {
                        throw new BusinessException(ErrorCode.FORBIDDEN,
                                "Truy cập bị từ chối: Bảng/View '" + rawTable + "' không nằm trong danh sách View an toàn cho AI!");
                    }
                }
            }

            if (!(select.getSelectBody() instanceof PlainSelect plainSelect)) {
                throw new BusinessException(ErrorCode.FORBIDDEN,
                        "Truy vấn AI chỉ hỗ trợ câu lệnh SELECT đơn giản trên View cho phép!");
            }
            Limit lim = plainSelect.getLimit();
            if (lim == null) {
                plainSelect.setLimit(new Limit().withRowCount(new LongValue(50)));
            } else if (lim.getRowCount() instanceof LongValue lv && lv.getValue() > MAX_LIMIT) {
                lim.setRowCount(new LongValue(MAX_LIMIT));
            }

            return select.toString();
        } catch (BusinessException be) {
            throw be;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Cú pháp SQL do AI sinh ra không hợp lệ: " + e.getMessage());
        }
    }

    /**
     * Tiêm điều kiện `warehouse_code = '<code'>` vào mọi PlainSelect (gồm cả subquery, derived table và CTE)
     * với alias chính xác của bảng/view kho để cưỡng bức cách ly kho ở tầng SQL và tránh lỗi ambiguous column.
     */
    public String enforceWarehouseScope(String safeSql, String warehouseCode) {
        if (warehouseCode == null || warehouseCode.isBlank()) {
            return safeSql;
        }
        String targetCode = warehouseCode.trim();
        try {
            Statement statement = CCJSqlParserUtil.parse(safeSql);
            if (!(statement instanceof Select select)) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "Truy vấn AI không hỗ trợ kiểm soát phạm vi kho!");
            }

            if (select.getWithItemsList() != null) {
                for (WithItem wi : select.getWithItemsList()) {
                    if (wi.getSelect() != null) {
                        scopeSelect(wi.getSelect(), targetCode);
                    }
                }
            }
            scopeSelect(select, targetCode);
            return select.toString();
        } catch (BusinessException be) {
            throw be;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Không thể áp đặt điều kiện phạm vi kho lên SQL AI!");
        }
    }

    private void scopeSelect(Select body, String warehouseCode) {
        if (body == null) return;
        if (body instanceof net.sf.jsqlparser.statement.select.ParenthesedSelect ps) {
            scopeSelect(ps.getSelect(), warehouseCode);
            return;
        }
        if (body instanceof net.sf.jsqlparser.statement.select.SetOperationList setList && setList.getSelects() != null) {
            for (Select sub : setList.getSelects()) {
                scopeSelect(sub, warehouseCode);
            }
            return;
        }
        if (!(body instanceof PlainSelect plainSelect)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Truy vấn AI không hỗ trợ cấu trúc SQL phức tạp!");
        }

        // Duyệt đệ quy các subquery trong SELECT items và WHERE
        if (plainSelect.getSelectItems() != null) {
            for (var si : plainSelect.getSelectItems()) {
                if (si.getExpression() != null) {
                    scopeExpressionSubqueries(si.getExpression(), warehouseCode);
                }
            }
        }
        if (plainSelect.getWhere() != null) {
            scopeExpressionSubqueries(plainSelect.getWhere(), warehouseCode);
        }

        java.util.List<String> scopedRefs = new java.util.ArrayList<>();
        collectScopedRefs(plainSelect.getFromItem(), warehouseCode, scopedRefs);
        if (plainSelect.getJoins() != null) {
            for (var join : plainSelect.getJoins()) {
                collectScopedRefs(join.getRightItem(), warehouseCode, scopedRefs);
            }
        }

        for (String qualifier : scopedRefs) {
            Column col = qualifier == null ? new Column("warehouse_code") : new Column(new net.sf.jsqlparser.schema.Table(qualifier), "warehouse_code");
            EqualsTo whCond = new EqualsTo()
                    .withLeftExpression(col)
                    .withRightExpression(new StringValue(warehouseCode));
            Expression existingWhere = plainSelect.getWhere();
            plainSelect.setWhere(existingWhere == null
                    ? whCond
                    : new AndExpression(new net.sf.jsqlparser.expression.Parenthesis(existingWhere), whCond));
        }
    }

    private void collectScopedRefs(net.sf.jsqlparser.statement.select.FromItem fromItem, String warehouseCode, java.util.List<String> scopedRefs) {
        if (fromItem instanceof net.sf.jsqlparser.schema.Table table) {
            String cleanName = table.getName() == null ? "" : table.getName().replace("`", "").toLowerCase(Locale.ROOT);
            if (cleanName.startsWith("wms_db.")) {
                cleanName = cleanName.substring("wms_db.".length());
            }
            if (DEFAULT_ALLOWED_VIEWS.contains(cleanName)) {
                String qualifier = (table.getAlias() != null && table.getAlias().getName() != null)
                        ? table.getAlias().getName()
                        : null;
                scopedRefs.add(qualifier);
            }
        } else if (fromItem instanceof net.sf.jsqlparser.statement.select.ParenthesedSelect ps && ps.getSelect() != null) {
            scopeSelect(ps.getSelect(), warehouseCode);
        }
    }

    private void scopeExpressionSubqueries(Expression expr, String warehouseCode) {
        if (expr == null) return;
        expr.accept(new net.sf.jsqlparser.expression.ExpressionVisitorAdapter() {
            @Override
            public void visit(net.sf.jsqlparser.statement.select.ParenthesedSelect ps) {
                if (ps.getSelect() != null) {
                    scopeSelect(ps.getSelect(), warehouseCode);
                }
            }
        });
    }

    public static Set<String> defaultAllowedViews() {
        return DEFAULT_ALLOWED_VIEWS;
    }
}
