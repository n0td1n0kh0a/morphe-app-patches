package me.toidicakhia.extension.t2s;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class T2sCompactRulesTest {

    @Test
    void shortLabelsLocalizeKnownPremadeRules() {
        assertEquals("Web links", T2sCompactRules.shortLabelFor("l.ek4", "en"));
        assertEquals("Liên kết web", T2sCompactRules.shortLabelFor("l.ek4", "vi"));
        assertEquals("Punctuation", T2sCompactRules.shortLabelFor("l.dk4", "en"));
        assertEquals("Dấu câu", T2sCompactRules.shortLabelFor("l.dk4", "vi"));
        assertEquals("Wikipedia", T2sCompactRules.shortLabelFor("l.fk4", "vi"));
        assertNull(T2sCompactRules.shortLabelFor("l.other", "en"));
    }

    @Test
    void dropdownTitleShowsActiveRuleCountInTheDeviceLanguage() {
        assertEquals("Pre-made rules (3 rules active)",
                T2sCompactRules.dropdownTitleFor("en", "Pre-made rules", 3));
        assertEquals("Pre-made rules (1 rule active)",
                T2sCompactRules.dropdownTitleFor("en", "Pre-made rules", 1));
        assertEquals("Quy tắc có sẵn (2 quy tắc đang bật)",
                T2sCompactRules.dropdownTitleFor("vi", "Quy tắc có sẵn", 2));
        assertEquals("预置规则 (0 条规则已启用)",
                T2sCompactRules.dropdownTitleFor("zh", "预置规则", 0));
    }
}
