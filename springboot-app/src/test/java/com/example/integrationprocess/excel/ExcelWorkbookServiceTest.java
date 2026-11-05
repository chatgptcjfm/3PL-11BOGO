package com.example.integrationprocess.excel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;

import com.example.integrationprocess.report.DailyReportController;
import com.example.integrationprocess.report.ReportExportService;

class ExcelWorkbookServiceTest {
    private final ExcelWorkbookService service = new ExcelWorkbookService();

    @Test
    void createsAndReadsOoxmlWorkbook() throws Exception {
        byte[] workbook = service.createSampleWorkbook();
        Map<String, Object> result = service.analyze(new ByteArrayInputStream(workbook));

        assertTrue(workbook.length > 0);
        assertEquals(1, result.get("sheetCount"));
        List<?> sheets = (List<?>) result.get("sheets");
        Map<?, ?> firstSheet = (Map<?, ?>) sheets.get(0);
        assertEquals("공정목록", firstSheet.get("name"));
        assertEquals(3, firstSheet.get("nonEmptyRows"));
    }

    @Test
    void createsDailyReportWorkbookWithUnitSafeTotalsAndBoldAverageRate() throws Exception {
        ReportExportService exporter = new ReportExportService();
        List<DailyReportController.Center> centers = List.of(
                new DailyReportController.Center("수도권센터", 100, 90, 10, new BigDecimal("0.9"), 8),
                new DailyReportController.Center("경남센터(제지)", 500, 500, 0, BigDecimal.ONE, 0),
                new DailyReportController.Center("제주센터", 100, 100, 0, BigDecimal.ONE, 0));
        List<DailyReportController.Issue> issues = List.of(
                new DailyReportController.Issue("수도권센터", "미배송", "미상차", 1, 8, null),
                new DailyReportController.Issue("경남센터(제지)", "결품", "기타", 2, 500, null));

        byte[] bytes = exporter.createWorkbook(LocalDate.of(2026, 11, 3), centers, issues);
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertEquals(ReportExportService.SHEET_NAME, workbook.getSheetAt(0).getSheetName());
            var sheet = workbook.getSheetAt(0);
            assertEquals(200d, sheet.getRow(2).getCell(1).getNumericCellValue());
            assertEquals(190d, sheet.getRow(3).getCell(1).getNumericCellValue());
            assertEquals(org.apache.poi.ss.usermodel.IndexedColors.GREY_25_PERCENT.getIndex(),
                    sheet.getRow(1).getCell(0).getCellStyle().getFillForegroundColor());
            assertEquals(org.apache.poi.ss.usermodel.IndexedColors.GREY_25_PERCENT.getIndex(),
                    sheet.getRow(6).getCell(0).getCellStyle().getFillForegroundColor());
            assertEquals("합계", sheet.getRow(13).getCell(0).getStringCellValue());
            assertEquals(200d, sheet.getRow(13).getCell(2).getNumericCellValue());
            assertEquals(190d, sheet.getRow(13).getCell(3).getNumericCellValue());
            assertEquals(0.96666667d, sheet.getRow(13).getCell(6).getNumericCellValue(), 0.000001d);
            assertEquals("0.0%", sheet.getRow(5).getCell(1).getCellStyle().getDataFormatString());
            assertEquals("0.0%", sheet.getRow(10).getCell(6).getCellStyle().getDataFormatString());
            assertEquals("0.0%", sheet.getRow(13).getCell(6).getCellStyle().getDataFormatString());
            assertTrue(workbook.getFontAt(sheet.getRow(13).getCell(2).getCellStyle().getFontIndex()).getBold());
            assertEquals("BOX", sheet.getRow(10).getCell(1).getStringCellValue());
            assertEquals("합계", sheet.getRow(19).getCell(0).getStringCellValue());
            assertEquals(3, sheet.getRow(19).getCell(4).getNumericCellValue());
            assertEquals("단위별 합계 ↓", sheet.getRow(19).getCell(5).getStringCellValue());
            assertTrue(sheet.getMergedRegions().stream().anyMatch(region ->
                    region.getFirstRow() == 19 && region.getLastRow() == 19
                            && region.getFirstColumn() == 0 && region.getLastColumn() == 2));
            assertEquals("BOX 합계", sheet.getRow(20).getCell(0).getStringCellValue());
            assertEquals(8, sheet.getRow(20).getCell(5).getNumericCellValue());
            assertEquals("KG 합계", sheet.getRow(21).getCell(0).getStringCellValue());
            assertEquals(500, sheet.getRow(21).getCell(5).getNumericCellValue());
        }
    }
}
