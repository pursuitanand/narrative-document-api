package com.company.documents.audit;

import com.company.documents.dto.audit.FieldChange;
import com.company.documents.entity.enums.ChangeType;
import com.company.documents.util.JsonUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the version-comparison engine.
 *
 * <p>This is the component an auditor's conclusions rest on, so the tests pin down the properties that make a diff
 * trustworthy: it reports the deepest changed location rather than a whole subtree, it does not confuse absence with a
 * JSON null, and it is insensitive to key order.</p>
 */
class JsonDiffCalculatorTest {

    private JsonDiffCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new JsonDiffCalculator();
    }

    @Test
    @DisplayName("identical documents produce no changes")
    void noChanges() {
        String json = "{\"a\":1,\"b\":{\"c\":\"x\"}}";
        assertThat(calculator.diff(JsonUtils.readTree(json), JsonUtils.readTree(json))).isEmpty();
    }

    @Test
    @DisplayName("key order is not a change")
    void keyOrderIsIgnored() {
        List<FieldChange> changes = calculator.diff(
                JsonUtils.readTree("{\"a\":1,\"b\":2}"),
                JsonUtils.readTree("{\"b\":2,\"a\":1}"));

        assertThat(changes)
                .as("a text diff would report this as a change; a structural diff must not")
                .isEmpty();
    }

    @Test
    @DisplayName("a scalar edit is reported at the deepest changed path, not at its parent")
    void reportsDeepestPath() {
        List<FieldChange> changes = calculator.diff(
                JsonUtils.readTree("{\"sections\":[{\"title\":\"Plan\",\"body\":\"old\"}]}"),
                JsonUtils.readTree("{\"sections\":[{\"title\":\"Plan\",\"body\":\"new\"}]}"));

        assertThat(changes).hasSize(1);
        assertThat(changes.get(0).getPath()).isEqualTo("/sections/0/body");
        assertThat(changes.get(0).getChangeType()).isEqualTo(ChangeType.MODIFIED);
        assertThat(changes.get(0).getOldValue().asText()).isEqualTo("old");
        assertThat(changes.get(0).getNewValue().asText()).isEqualTo("new");
    }

    @Test
    @DisplayName("added and removed fields are distinguished")
    void additionsAndRemovals() {
        List<FieldChange> changes = calculator.diff(
                JsonUtils.readTree("{\"keep\":1,\"gone\":2}"),
                JsonUtils.readTree("{\"keep\":1,\"fresh\":3}"));

        assertThat(changes).hasSize(2);
        assertThat(changes).extracting("path", "changeType")
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("/fresh", ChangeType.ADDED),
                        org.assertj.core.groups.Tuple.tuple("/gone", ChangeType.REMOVED));
    }

    @Test
    @DisplayName("replacing a value with JSON null is a change, not an absence")
    void nullIsAValue() {
        List<FieldChange> changes = calculator.diff(
                JsonUtils.readTree("{\"note\":\"something\"}"),
                JsonUtils.readTree("{\"note\":null}"));

        assertThat(changes)
                .as("a clinician can deliberately clear a field; that must appear in the history")
                .hasSize(1);
        assertThat(changes.get(0).getChangeType()).isEqualTo(ChangeType.MODIFIED);
        assertThat(changes.get(0).getNewValue().isNull()).isTrue();
    }

    @Test
    @DisplayName("array growth and shrinkage are reported per element")
    void arrayLengthChanges() {
        List<FieldChange> grown = calculator.diff(
                JsonUtils.readTree("{\"items\":[\"a\"]}"),
                JsonUtils.readTree("{\"items\":[\"a\",\"b\"]}"));

        assertThat(grown).hasSize(1);
        assertThat(grown.get(0).getPath()).isEqualTo("/items/1");
        assertThat(grown.get(0).getChangeType()).isEqualTo(ChangeType.ADDED);

        List<FieldChange> shrunk = calculator.diff(
                JsonUtils.readTree("{\"items\":[\"a\",\"b\"]}"),
                JsonUtils.readTree("{\"items\":[\"a\"]}"));

        assertThat(shrunk).hasSize(1);
        assertThat(shrunk.get(0).getPath()).isEqualTo("/items/1");
        assertThat(shrunk.get(0).getChangeType()).isEqualTo(ChangeType.REMOVED);
    }

    @Test
    @DisplayName("a container replaced by a scalar is reported whole, since there is no inner correspondence")
    void kindChangeReportedWhole() {
        List<FieldChange> changes = calculator.diff(
                JsonUtils.readTree("{\"section\":{\"body\":\"text\"}}"),
                JsonUtils.readTree("{\"section\":\"text\"}"));

        assertThat(changes).hasSize(1);
        assertThat(changes.get(0).getPath()).isEqualTo("/section");
        assertThat(changes.get(0).getChangeType()).isEqualTo(ChangeType.MODIFIED);
    }

    @Test
    @DisplayName("a key containing a slash cannot forge a path segment")
    void jsonPointerEscaping() {
        List<FieldChange> changes = calculator.diff(
                JsonUtils.readTree("{\"a/b\":1}"),
                JsonUtils.readTree("{\"a/b\":2}"));

        assertThat(changes).hasSize(1);
        assertThat(changes.get(0).getPath())
                .as("RFC 6901 escaping keeps the key one segment")
                .isEqualTo("/a~1b");
    }

    @Test
    @DisplayName("a missing snapshot is treated as nothing having been there")
    void nullSnapshotsAreSafe() {
        List<FieldChange> added = calculator.diff(null, JsonUtils.readTree("{\"a\":1}"));
        assertThat(added).hasSize(1);
        assertThat(added.get(0).getChangeType()).isEqualTo(ChangeType.ADDED);

        List<FieldChange> removed = calculator.diff(JsonUtils.readTree("{\"a\":1}"), null);
        assertThat(removed).hasSize(1);
        assertThat(removed.get(0).getChangeType()).isEqualTo(ChangeType.REMOVED);

        assertThat(calculator.diff(null, null)).isEmpty();
    }

    @Test
    @DisplayName("changes are ordered by path so the same comparison always presents identically")
    void deterministicOrdering() {
        List<FieldChange> changes = calculator.diff(
                JsonUtils.readTree("{\"z\":1,\"a\":1,\"m\":1}"),
                JsonUtils.readTree("{\"z\":2,\"a\":2,\"m\":2}"));

        assertThat(changes).extracting("path").containsExactly("/a", "/m", "/z");
    }
}
