package com.tutorhub.student.service;

import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.text.SearchText;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** The Excel layout for importing students: reads an uploaded file and builds the empty template. */
final class StudentSheet {

    static final int MAX_ROWS = 1000;
    static final int MAX_BYTES = 1024 * 1024;

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter SHOWN_DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    static {
        // A small file can unpack to gigabytes. This is far more than MAX_ROWS rows need.
        ZipSecureFile.setMaxEntrySize(20L * 1024 * 1024);
    }

    enum Column {
        STUDENT_NAME("Họ và tên học sinh", "Bắt buộc.", "Nguyễn Minh An"),
        STUDENT_CODE("Mã học sinh", "Để trống để tự tạo. Chỉ gồm chữ không dấu, số và . _ -", "HS2026-01"),
        DATE_OF_BIRTH("Ngày sinh", "Ngày/tháng/năm.", "25/03/2012"),
        GUARDIAN_NAME("Họ và tên phụ huynh", "Để trống nếu chưa có thông tin phụ huynh.", "Phạm Thị Lan"),
        RELATIONSHIP("Quan hệ", "Bố, Mẹ hoặc Khác. Để trống là Khác.", "Mẹ"),
        GUARDIAN_EMAIL("Email phụ huynh", "Cần email hoặc số điện thoại. Anh chị em dùng chung email sẽ có chung"
                + " một hồ sơ phụ huynh.", "phuhuynh@example.com"),
        GUARDIAN_PHONE("Số điện thoại phụ huynh", "Cần email hoặc số điện thoại.", "0912345678");

        final String header;
        final String hint;
        final String example;

        Column(String header, String hint, String example) {
            this.header = header;
            this.hint = hint;
            this.example = example;
        }
    }

    /** Values of one row as text; empty cells are null and dates are dd/MM/yyyy. */
    record Line(int number, Map<Column, String> values) {

        String get(Column column) {
            return values.get(column);
        }
    }

    private StudentSheet() {
    }

    static List<Line> read(byte[] file) {
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            Sheet sheet = workbook.getSheetAt(0);
            Map<Column, Integer> positions = positions(sheet.getRow(0));
            List<Line> lines = new ArrayList<>();
            for (Row row : sheet) {
                if (row.getRowNum() == 0) {
                    continue;
                }
                Map<Column, String> values = new EnumMap<>(Column.class);
                positions.forEach((column, index) -> {
                    String text = text(row.getCell(index), column);
                    if (!text.isEmpty()) {
                        values.put(column, text);
                    }
                });
                if (!values.isEmpty()) {
                    if (lines.size() == MAX_ROWS) {
                        throw ApiException.badRequest("IMPORT_TOO_MANY_ROWS", "The file has more than 1000 students");
                    }
                    lines.add(new Line(row.getRowNum() + 1, values));
                }
            }
            return lines;
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            // POI reports broken, encrypted, old .xls and oversized files with many unrelated exception types.
            throw ApiException.badRequest("IMPORT_FILE_INVALID", "The file is not a readable .xlsx workbook");
        }
    }

    /** Dates typed as text and real Excel dates arrive in the same form. */
    static LocalDate parseDate(String text) throws DateTimeParseException {
        return LocalDate.parse(text, DATE);
    }

    static byte[] template() {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle bold = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            bold.setFont(font);
            // Text cells keep the leading zero of phone numbers and never turn dates around.
            CellStyle text = workbook.createCellStyle();
            text.setDataFormat(workbook.createDataFormat().getFormat("@"));

            Sheet data = workbook.createSheet("Học sinh");
            Row header = data.createRow(0);
            Sheet guide = workbook.createSheet("Hướng dẫn");
            write(guide.createRow(0), bold, "Cột", "Cách điền", "Ví dụ");
            for (Column column : Column.values()) {
                int i = column.ordinal();
                write(header, i, column.header, bold);
                data.setDefaultColumnStyle(i, text);
                data.setColumnWidth(i, 26 * 256);
                write(guide.createRow(i + 1), null, column.header, column.hint, column.example);
            }
            write(guide.createRow(Column.values().length + 2), null,
                    "Điền từ dòng 2 của trang Học sinh, mỗi dòng một học sinh, tối đa " + MAX_ROWS + " dòng.");
            guide.setColumnWidth(0, 28 * 256);
            guide.setColumnWidth(1, 70 * 256);
            guide.setColumnWidth(2, 26 * 256);
            data.createFreezePane(0, 1);
            int relationship = Column.RELATIONSHIP.ordinal();
            DataValidationHelper validation = data.getDataValidationHelper();
            data.addValidationData(validation.createValidation(
                    validation.createExplicitListConstraint(new String[] {"Bố", "Mẹ", "Khác"}),
                    new CellRangeAddressList(1, MAX_ROWS, relationship, relationship)));
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not build the import template", ex);
        }
    }

    /** Columns are found by header text, so their order does not matter and extra ones are ignored. */
    private static Map<Column, Integer> positions(Row header) {
        Map<Column, Integer> positions = new EnumMap<>(Column.class);
        if (header != null) {
            for (Cell cell : header) {
                String name = SearchText.normalize(text(cell, null));
                for (Column column : Column.values()) {
                    if (SearchText.normalize(column.header).equals(name)) {
                        positions.putIfAbsent(column, cell.getColumnIndex());
                    }
                }
            }
        }
        if (positions.size() < Column.values().length) {
            throw ApiException.badRequest("IMPORT_COLUMNS_MISSING", "Use the headers of the template");
        }
        return positions;
    }

    private static String text(Cell cell, Column column) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        if (type == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate().format(SHOWN_DATE);
        }
        DataFormatter formatter = new DataFormatter();
        formatter.setUseCachedValuesForFormulaCells(true);
        String text = formatter.formatCellValue(cell).strip().replaceAll("\\s+", " ");
        if (type == CellType.NUMERIC && column == Column.GUARDIAN_PHONE) {
            // Excel drops the leading zero of a phone number typed into a number cell.
            String digits = String.valueOf((long) cell.getNumericCellValue());
            return digits.length() == 9 ? "0" + digits : digits;
        }
        return text;
    }

    private static void write(Row row, CellStyle style, String... values) {
        for (int i = 0; i < values.length; i++) {
            write(row, i, values[i], style);
        }
    }

    private static void write(Row row, int column, String value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(value);
        if (style != null) {
            cell.setCellStyle(style);
        }
    }
}
