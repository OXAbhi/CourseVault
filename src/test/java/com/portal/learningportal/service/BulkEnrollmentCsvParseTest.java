package com.portal.learningportal.service;

import com.portal.learningportal.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BulkEnrollmentCsvParseTest {

    private static List<String> values(String csv) {
        return BulkEnrollmentService.parse(csv).stream().map(BulkEnrollmentService.CsvValue::value).toList();
    }

    @Test
    void plainListWithoutHeader() {
        assertThat(values("alice\r\nbob\n\n  carol  \n")).containsExactly("alice", "bob", "carol");
    }

    @Test
    void headerPicksUsernameColumnEvenIfNotFirst() {
        assertThat(values("Name,Username,Email\nAlice,alice,a@x.com\nBob,bob,b@x.com"))
                .containsExactly("alice", "bob");
    }

    @Test
    void emailOnlyHeaderUsesEmailColumn() {
        assertThat(values("name,email\nAlice,a@x.com")).containsExactly("a@x.com");
    }

    @Test
    void handlesBomQuotesSemicolonsAndComments() {
        String csv = (char) 0xFEFF + "username;name\n# comment\n\"alice\";\"Smith, A\"\nbob;B";
        assertThat(values(csv)).containsExactly("alice", "bob");
    }

    @Test
    void readsNameAndEmailColumnsAlongsideUsername() {
        List<BulkEnrollmentService.CsvValue> parsed = BulkEnrollmentService.parse(
                "Name,Username,Email,Roll No\nRahul Kumar Mehta,rahul,rahul@x.com,1\nKavya,,kavya@x.com,2");
        assertThat(parsed.get(0)).isEqualTo(
                new BulkEnrollmentService.CsvValue(2, "rahul", "rahul@x.com", "Rahul", "Kumar Mehta"));
        assertThat(parsed.get(1)).isEqualTo(
                new BulkEnrollmentService.CsvValue(3, null, "kavya@x.com", "Kavya", null));
    }

    @Test
    void firstAndLastNameColumns() {
        var v = BulkEnrollmentService.parse("first_name,last name,E-mail\nAsha,Rao,a@x.com").get(0);
        assertThat(v.firstName()).isEqualTo("Asha");
        assertThat(v.lastName()).isEqualTo("Rao");
        assertThat(v.email()).isEqualTo("a@x.com");
    }

    @Test
    void reportsOriginalLineNumbers() {
        List<BulkEnrollmentService.CsvValue> parsed = BulkEnrollmentService.parse("username\n\nalice\n#x\nbob");
        assertThat(parsed).extracting(BulkEnrollmentService.CsvValue::line).containsExactly(3, 5);
    }

    @Test
    void rejectsEmptyAndOversizedFiles() {
        assertThatThrownBy(() -> BulkEnrollmentService.parse("username\n")).isInstanceOf(BadRequestException.class);
        String big = "x\n".repeat(BulkEnrollmentService.MAX_ROWS + 1);
        assertThatThrownBy(() -> BulkEnrollmentService.parse(big)).isInstanceOf(BadRequestException.class);
    }
}
