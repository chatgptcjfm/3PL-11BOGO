package com.example.integrationprocess.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.function.ToIntFunction;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

@Service
public class ReportExportService {
    public static final String SHEET_NAME = "3PL 집계현황";
    private static final String PAPER_CENTER = "경남센터(제지)";

    public byte[] createWorkbook(
            LocalDate reportDate,
            List<DailyReportController.Center> centers,
            List<DailyReportController.Issue> issues) throws IOException {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(SHEET_NAME);
            ExportStyles styles = createStyles(workbook);
            int rowIndex = 0;
            int boxOrder = sumBoxCenters(centers, DailyReportController.Center::orderBoxes);
            int boxDelivered = sumBoxCenters(centers, DailyReportController.Center::deliveredBoxes);
            int boxShortage = sumBoxCenters(centers, DailyReportController.Center::shortageBoxes);
            int boxUnshipped = sumBoxCenters(centers, DailyReportController.Center::unshippedBoxes);
            BigDecimal boxDeliveryRate = boxOrder == 0
                    ? BigDecimal.ZERO
                    : BigDecimal.valueOf(boxDelivered).divide(BigDecimal.valueOf(boxOrder), 8, RoundingMode.HALF_UP);

            rowIndex = addSectionTitle(sheet, rowIndex, "■ 총집계", 2, styles.sectionTitle());
            rowIndex = addKeyValue(sheet, rowIndex, "보고일", reportDate.toString(), styles.summaryLabel(), styles.value());
            rowIndex = addKeyValue(sheet, rowIndex, "주문량(BOX)", boxOrder, styles.summaryLabel(), styles.number());
            rowIndex = addKeyValue(sheet, rowIndex, "납품량(BOX)", boxDelivered, styles.summaryLabel(), styles.number());
            rowIndex = addKeyValue(sheet, rowIndex, "결품량(BOX)", boxShortage, styles.summaryLabel(), styles.number());
            rowIndex = addKeyValue(sheet, rowIndex, "납품율(%)", boxDeliveryRate, styles.summaryLabel(), styles.percent());
            rowIndex = addKeyValue(sheet, rowIndex, "미배송량(BOX)", boxUnshipped, styles.summaryLabel(), styles.number());
            rowIndex += 1;

            rowIndex = addSectionTitle(sheet, rowIndex, "■ 센터현황", 7, styles.sectionTitle());
            Row centerHeader = sheet.createRow(rowIndex++);
            String[] centerHeaders = {"센터", "단위", "주문량", "납품량", "결품량", "미배송량", "납품율(%)"};
            for (int column = 0; column < centerHeaders.length; column++) {
                setText(centerHeader.createCell(column), centerHeaders[column], styles.header());
            }

            BigDecimal rateSum = BigDecimal.ZERO;
            int rateCount = 0;
            for (DailyReportController.Center center : centers) {
                Row row = sheet.createRow(rowIndex++);
                String unit = PAPER_CENTER.equals(center.centerName()) ? "KG" : "BOX";
                setText(row.createCell(0), center.centerName(), styles.body());
                setText(row.createCell(1), unit, styles.bodyCentered());
                setNumber(row.createCell(2), center.orderBoxes(), styles.number());
                setNumber(row.createCell(3), center.deliveredBoxes(), styles.number());
                setNumber(row.createCell(4), center.shortageBoxes(), styles.number());
                setNumber(row.createCell(5), center.unshippedBoxes(), styles.number());
                setRatio(row.createCell(6), center.deliveryRate(), styles.percent());
                rateSum = rateSum.add(ratio(center.deliveryRate()));
                rateCount++;
            }
            Row centerTotal = sheet.createRow(rowIndex++);
            setText(centerTotal.createCell(0), "합계", styles.totalCentered());
            setText(centerTotal.createCell(1), "BOX", styles.totalCentered());
            setNumber(centerTotal.createCell(2), boxOrder, styles.totalNumber());
            setNumber(centerTotal.createCell(3), boxDelivered, styles.totalNumber());
            setNumber(centerTotal.createCell(4), boxShortage, styles.totalNumber());
            setNumber(centerTotal.createCell(5), boxUnshipped, styles.totalNumber());
            BigDecimal averageRate = rateCount == 0
                    ? BigDecimal.ZERO
                    : rateSum.divide(BigDecimal.valueOf(rateCount), 8, RoundingMode.HALF_UP);
            setRatio(centerTotal.createCell(6), averageRate, styles.totalPercent());
            rowIndex += 1;

            rowIndex = addSectionTitle(sheet, rowIndex, "■ 결품 미배송 집계", 6, styles.sectionTitle());
            Row issueHeader = sheet.createRow(rowIndex++);
            String[] issueHeaders = {"센터", "유형", "원인", "단위", "건수", "수량"};
            for (int column = 0; column < issueHeaders.length; column++) {
                setText(issueHeader.createCell(column), issueHeaders[column], styles.header());
            }
            int totalIssueCount = 0;
            int totalBoxIssueQuantity = 0;
            int totalKgIssueQuantity = 0;
            boolean hasBoxIssues = false;
            boolean hasKgIssues = false;
            boolean hasIssues = false;
            for (DailyReportController.Issue issue : issues) {
                if (!List.of("결품", "미배송", "기타").contains(issue.issueType())) {
                    continue;
                }
                hasIssues = true;
                Row row = sheet.createRow(rowIndex++);
                String unit = PAPER_CENTER.equals(issue.centerName()) ? "KG" : "BOX";
                setText(row.createCell(0), issue.centerName(), styles.body());
                setText(row.createCell(1), issue.issueType(), styles.bodyCentered());
                setText(row.createCell(2), issue.causeCode() == null || issue.causeCode().isBlank() ? "미분류" : issue.causeCode(), styles.body());
                setText(row.createCell(3), unit, styles.bodyCentered());
                setNumber(row.createCell(4), issue.issueCount(), styles.number());
                setNumber(row.createCell(5), issue.boxCount(), styles.number());
                totalIssueCount += issue.issueCount();
                if ("KG".equals(unit)) {
                    totalKgIssueQuantity += issue.boxCount();
                    hasKgIssues = true;
                } else {
                    totalBoxIssueQuantity += issue.boxCount();
                    hasBoxIssues = true;
                }
            }
            if (!hasIssues) {
                Row empty = sheet.createRow(rowIndex++);
                setText(empty.createCell(0), "집계된 이슈가 없습니다.", styles.body());
            }
            Row issueTotal = sheet.createRow(rowIndex);
            setText(issueTotal.createCell(0), "합계", styles.totalCentered());
            issueTotal.createCell(1).setCellStyle(styles.totalCentered());
            issueTotal.createCell(2).setCellStyle(styles.totalCentered());
            sheet.addMergedRegion(new CellRangeAddress(issueTotal.getRowNum(), issueTotal.getRowNum(), 0, 2));
            setNumber(issueTotal.createCell(4), totalIssueCount, styles.totalNumber());
            if (hasBoxIssues && hasKgIssues) {
                setText(issueTotal.createCell(5), "단위별 합계 ↓", styles.totalCentered());
                Row boxTotal = sheet.createRow(++rowIndex);
                setText(boxTotal.createCell(0), "BOX 합계", styles.totalCentered());
                setText(boxTotal.createCell(3), "BOX", styles.totalCentered());
                setNumber(boxTotal.createCell(5), totalBoxIssueQuantity, styles.totalNumber());
                Row kgTotal = sheet.createRow(++rowIndex);
                setText(kgTotal.createCell(0), "KG 합계", styles.totalCentered());
                setText(kgTotal.createCell(3), "KG", styles.totalCentered());
                setNumber(kgTotal.createCell(5), totalKgIssueQuantity, styles.totalNumber());
            } else {
                setText(issueTotal.createCell(3), hasKgIssues ? "KG" : "BOX", styles.totalCentered());
                setNumber(issueTotal.createCell(5), hasKgIssues ? totalKgIssueQuantity : totalBoxIssueQuantity, styles.totalNumber());
            }

            int[] widths = {22, 13, 23, 11, 11, 13, 14};
            for (int column = 0; column < widths.length; column++) {
                sheet.setColumnWidth(column, widths[column] * 256);
            }
            sheet.createFreezePane(0, 1);
            sheet.getPrintSetup().setLandscape(true);
            sheet.setFitToPage(true);
            sheet.getPrintSetup().setFitWidth((short) 1);
            sheet.getPrintSetup().setFitHeight((short) 1);
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private ExportStyles createStyles(Workbook workbook) {
        Font regular = workbook.createFont();
        regular.setFontName("맑은 고딕");
        regular.setFontHeightInPoints((short) 10);

        Font bold = workbook.createFont();
        bold.setFontName("맑은 고딕");
        bold.setFontHeightInPoints((short) 10);
        bold.setBold(true);

        Font sectionFont = workbook.createFont();
        sectionFont.setFontName("맑은 고딕");
        sectionFont.setFontHeightInPoints((short) 11);
        sectionFont.setBold(true);

        CellStyle label = bordered(workbook, regular);
        label.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        label.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        CellStyle summaryLabel = bordered(workbook, regular);
        summaryLabel.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        summaryLabel.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        summaryLabel.setAlignment(HorizontalAlignment.LEFT);

        CellStyle value = bordered(workbook, regular);
        value.setAlignment(HorizontalAlignment.RIGHT);

        CellStyle number = bordered(workbook, regular);
        number.setAlignment(HorizontalAlignment.RIGHT);
        number.setDataFormat(workbook.createDataFormat().getFormat("#,##0;[Red]-#,##0;-"));

        CellStyle percent = bordered(workbook, regular);
        percent.setAlignment(HorizontalAlignment.RIGHT);
        percent.setDataFormat(workbook.createDataFormat().getFormat("0.0%"));

        CellStyle header = bordered(workbook, bold);
        header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        header.setAlignment(HorizontalAlignment.CENTER);

        CellStyle body = bordered(workbook, regular);
        CellStyle bodyCentered = bordered(workbook, regular);
        bodyCentered.setAlignment(HorizontalAlignment.CENTER);

        CellStyle sectionTitle = workbook.createCellStyle();
        sectionTitle.setFont(sectionFont);
        sectionTitle.setAlignment(HorizontalAlignment.LEFT);

        CellStyle totalCentered = bordered(workbook, bold);
        totalCentered.setAlignment(HorizontalAlignment.CENTER);
        CellStyle totalNumber = bordered(workbook, bold);
        totalNumber.setAlignment(HorizontalAlignment.RIGHT);
        totalNumber.setDataFormat(workbook.createDataFormat().getFormat("#,##0;[Red]-#,##0;-"));
        CellStyle totalPercent = bordered(workbook, bold);
        totalPercent.setAlignment(HorizontalAlignment.RIGHT);
        totalPercent.setDataFormat(workbook.createDataFormat().getFormat("0.0%"));
        return new ExportStyles(label, summaryLabel, value, number, percent, header, body, bodyCentered, sectionTitle,
                totalCentered, totalNumber, totalPercent);
    }

    private CellStyle bordered(Workbook workbook, Font font) {
        CellStyle style = workbook.createCellStyle();
        style.setFont(font);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        return style;
    }

    private int addSectionTitle(Sheet sheet, int rowIndex, String title, int columnCount, CellStyle style) {
        Row row = sheet.createRow(rowIndex++);
        setText(row.createCell(0), title, style);
        if (columnCount > 1) {
            sheet.addMergedRegion(new CellRangeAddress(row.getRowNum(), row.getRowNum(), 0, columnCount - 1));
        }
        return rowIndex;
    }

    private int sumBoxCenters(List<DailyReportController.Center> centers,
                              ToIntFunction<DailyReportController.Center> value) {
        return centers.stream()
                .filter(center -> !PAPER_CENTER.equals(center.centerName()))
                .mapToInt(value)
                .sum();
    }

    private int addKeyValue(Sheet sheet, int rowIndex, String label, String text, CellStyle labelStyle, CellStyle valueStyle) {
        Row row = sheet.createRow(rowIndex++);
        setText(row.createCell(0), label, labelStyle);
        setText(row.createCell(1), text, valueStyle);
        return rowIndex;
    }

    private int addKeyValue(Sheet sheet, int rowIndex, String label, int value, CellStyle labelStyle, CellStyle valueStyle) {
        Row row = sheet.createRow(rowIndex++);
        setText(row.createCell(0), label, labelStyle);
        setNumber(row.createCell(1), value, valueStyle);
        return rowIndex;
    }

    private int addKeyValue(Sheet sheet, int rowIndex, String label, BigDecimal value, CellStyle labelStyle, CellStyle valueStyle) {
        Row row = sheet.createRow(rowIndex++);
        setText(row.createCell(0), label, labelStyle);
        setRatio(row.createCell(1), value, valueStyle);
        return rowIndex;
    }

    private BigDecimal ratio(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private void setText(Cell cell, String value, CellStyle style) {
        cell.setCellValue(value == null ? "" : value);
        cell.setCellStyle(style);
    }

    private void setNumber(Cell cell, int value, CellStyle style) {
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private void setRatio(Cell cell, BigDecimal value, CellStyle style) {
        cell.setCellValue(ratio(value).doubleValue());
        cell.setCellStyle(style);
    }

    private record ExportStyles(
            CellStyle label,
            CellStyle summaryLabel,
            CellStyle value,
            CellStyle number,
            CellStyle percent,
            CellStyle header,
            CellStyle body,
            CellStyle bodyCentered,
            CellStyle sectionTitle,
            CellStyle totalCentered,
            CellStyle totalNumber,
            CellStyle totalPercent) {}
}
