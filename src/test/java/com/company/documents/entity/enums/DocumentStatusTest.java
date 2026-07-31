package com.company.documents.entity.enums;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the document lifecycle state machine.
 *
 * <p>Worth testing directly rather than only through the service: this enum <em>is</em> the lifecycle policy, so a
 * change to it silently changes what the API permits. These assertions state the intended rules explicitly, so
 * loosening one becomes a failing test rather than a quiet behaviour change.</p>
 */
class DocumentStatusTest {

    @Test
    @DisplayName("a draft may be verified or deleted, and nothing else")
    void draftTransitions() {
        assertThat(DocumentStatus.DRAFT.canTransitionTo(DocumentStatus.VERIFIED)).isTrue();
        assertThat(DocumentStatus.DRAFT.canTransitionTo(DocumentStatus.DELETED)).isTrue();
        assertThat(DocumentStatus.DRAFT.canTransitionTo(DocumentStatus.DRAFT)).isFalse();
    }

    @Test
    @DisplayName("a verified document is locked: it may only be deleted")
    void verifiedIsLocked() {
        assertThat(DocumentStatus.VERIFIED.canTransitionTo(DocumentStatus.DELETED)).isTrue();
        assertThat(DocumentStatus.VERIFIED.canTransitionTo(DocumentStatus.DRAFT))
                .as("a verified document must not silently become editable again")
                .isFalse();
        assertThat(DocumentStatus.VERIFIED.canTransitionTo(DocumentStatus.VERIFIED)).isFalse();
    }

    @Test
    @DisplayName("a deleted document may only return to DRAFT, never straight back to VERIFIED")
    void deletedRestoresToDraftOnly() {
        assertThat(DocumentStatus.DELETED.canTransitionTo(DocumentStatus.DRAFT)).isTrue();
        assertThat(DocumentStatus.DELETED.canTransitionTo(DocumentStatus.VERIFIED))
                .as("sign-off must not be inherited across a deletion")
                .isFalse();
    }

    @Test
    @DisplayName("only a draft is editable")
    void editability() {
        assertThat(DocumentStatus.DRAFT.isEditable()).isTrue();
        assertThat(DocumentStatus.VERIFIED.isEditable()).isFalse();
        assertThat(DocumentStatus.DELETED.isEditable()).isFalse();
    }

    @Test
    @DisplayName("a null target is never a permitted transition")
    void nullTargetRejected() {
        for (DocumentStatus status : DocumentStatus.values()) {
            assertThat(status.canTransitionTo(null)).isFalse();
        }
    }
}
