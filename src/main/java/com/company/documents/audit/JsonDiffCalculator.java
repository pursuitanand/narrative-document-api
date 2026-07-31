package com.company.documents.audit;

import com.company.documents.dto.audit.FieldChange;
import com.company.documents.entity.enums.ChangeType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Computes the field-level difference between two narrative snapshots.
 *
 * <h2>Design</h2>
 * <p>A structural walk producing JSON pointers, not a text diff. A line-based comparison of serialised JSON would
 * report formatting and key-order changes as content changes, which is worse than useless to a reviewer asking what
 * a clinician actually altered. Pointers also match
 * {@link com.company.documents.entity.json.ValidationRule}'s {@code fieldPath}, so a reported change and the rule
 * governing it are named identically.</p>
 *
 * <p>Differences are reported at the deepest point that changed: editing one sentence in one section yields one
 * change at {@code /sections/2/body}, not a wholesale replacement of {@code /sections}. Containers are only reported
 * whole when they appear, disappear, or change kind (an object becoming an array), because in those cases there is no
 * meaningful inner correspondence to walk.</p>
 *
 * <p>Stateless and therefore a safe singleton. No input bound is enforced here: payload size is already capped
 * before content is ever stored, which bounds the diff by construction.</p>
 */
@Component
public class JsonDiffCalculator {

    /**
     * Compares two snapshots.
     *
     * @param oldNode content of the older revision; {@code null} or missing is treated as "nothing was there"
     * @param newNode content of the newer revision; {@code null} or missing is treated as "nothing is there"
     * @return differences ordered by JSON pointer, so two calls on the same input present identically; empty when
     *         the snapshots are equivalent
     */
    public List<FieldChange> diff(JsonNode oldNode, JsonNode newNode) {
        List<FieldChange> changes = new ArrayList<FieldChange>();
        compare("", normalise(oldNode), normalise(newNode), changes);
        Collections.sort(changes, new Comparator<FieldChange>() {
            @Override
            public int compare(FieldChange left, FieldChange right) {
                return left.getPath().compareTo(right.getPath());
            }
        });
        return changes;
    }

    private JsonNode normalise(JsonNode node) {
        return node == null ? MissingNode.getInstance() : node;
    }

    /**
     * Recursive comparison of one location.
     *
     * @param path    JSON pointer of the location being compared; empty string for the document root
     * @param oldNode value at that location in the older revision
     * @param newNode value at that location in the newer revision
     * @param changes accumulator
     */
    private void compare(String path, JsonNode oldNode, JsonNode newNode, List<FieldChange> changes) {
        boolean oldAbsent = isAbsent(oldNode);
        boolean newAbsent = isAbsent(newNode);

        if (oldAbsent && newAbsent) {
            return;
        }
        if (oldAbsent) {
            changes.add(change(path, ChangeType.ADDED, null, newNode));
            return;
        }
        if (newAbsent) {
            changes.add(change(path, ChangeType.REMOVED, oldNode, null));
            return;
        }
        if (oldNode.equals(newNode)) {
            return;
        }

        if (oldNode.isObject() && newNode.isObject()) {
            compareObjects(path, oldNode, newNode, changes);
            return;
        }
        if (oldNode.isArray() && newNode.isArray()) {
            compareArrays(path, oldNode, newNode, changes);
            return;
        }

        // Differing kinds, or two differing scalars: there is nothing finer to report than "this value changed".
        changes.add(change(path, ChangeType.MODIFIED, oldNode, newNode));
    }

    private void compareObjects(String path, JsonNode oldNode, JsonNode newNode, List<FieldChange> changes) {
        // Insertion-ordered union so a field present only in the older revision is still visited.
        Set<String> fields = new LinkedHashSet<String>();
        for (Iterator<String> it = oldNode.fieldNames(); it.hasNext(); ) {
            fields.add(it.next());
        }
        for (Iterator<String> it = newNode.fieldNames(); it.hasNext(); ) {
            fields.add(it.next());
        }
        for (String field : fields) {
            compare(path + "/" + escape(field), oldNode.get(field), newNode.get(field), changes);
        }
    }

    private void compareArrays(String path, JsonNode oldNode, JsonNode newNode, List<FieldChange> changes) {
        // Positional comparison. An insertion in the middle of an array therefore reports every following element
        // as modified, which is honest about what a positional payload actually means: element 3 is a different
        // element now. Matching elements by identity would need a per-document-type key this service does not have.
        int max = Math.max(oldNode.size(), newNode.size());
        for (int i = 0; i < max; i++) {
            JsonNode oldElement = i < oldNode.size() ? oldNode.get(i) : null;
            JsonNode newElement = i < newNode.size() ? newNode.get(i) : null;
            compare(path + "/" + i, oldElement, newElement, changes);
        }
    }

    private FieldChange change(String path, ChangeType type, JsonNode oldValue, JsonNode newValue) {
        return FieldChange.builder()
                .path(path.isEmpty() ? "/" : path)
                .changeType(type)
                .oldValue(oldValue)
                .newValue(newValue)
                .build();
    }

    private boolean isAbsent(JsonNode node) {
        // A JSON null is a value a clinician can deliberately set, so it is not treated as absence: replacing a
        // value with null must be reported as a change, not as a no-op.
        return node == null || node.isMissingNode();
    }

    /**
     * Escapes a field name for use in a JSON pointer, per RFC 6901.
     *
     * @param field raw field name
     * @return the name with {@code ~} and {@code /} escaped, so a key containing a slash cannot forge a path segment
     */
    private String escape(String field) {
        return field.replace("~", "~0").replace("/", "~1");
    }
}
