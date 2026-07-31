package com.company.documents.entity.enums;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Nature of a single difference between two versions of a narrative payload.
 *
 * <p>Not persisted: a diff is computed on read from two stored snapshots, never stored itself.</p>
 */
@Schema(description = "Nature of a single difference between two revisions: ADDED is present in the newer version"
                    + " only, REMOVED in the older only, MODIFIED in both with different values.")
public enum ChangeType {

    /** Field is present in the newer version only. */
    ADDED,

    /** Field is present in the older version only. */
    REMOVED,

    /** Field exists in both versions with different values. */
    MODIFIED
}
