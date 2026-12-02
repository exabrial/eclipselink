/*
 * Copyright (c) 2026 Contributors to the Eclipse Foundation.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v. 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0,
 * or the Eclipse Distribution License v. 1.0 which is available at
 * http://www.eclipse.org/org/documents/edl-v10.php.
 *
 * SPDX-License-Identifier: EPL-2.0 OR BSD-3-Clause
 */

// Contributors:
//     03/04/2025 - mb-dbc-dk
//       - 2378: Original reproducer, https://github.com/eclipse-ee4j/eclipselink/issues/2378
//     12/02/2026 - Jonathan S. Fisher
//       - 2378: Primary key type converted by an AttributeConverter
package org.eclipse.persistence.jpa.converter.model.pk;

public enum PkType {
    ALPHA(1), BETA(2);

    private final int code;

    PkType(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static PkType fromCode(int code) {
        for (PkType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown code: " + code);
    }
}
