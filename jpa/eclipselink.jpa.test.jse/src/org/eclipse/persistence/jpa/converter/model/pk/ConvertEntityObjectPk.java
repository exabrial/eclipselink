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
//       - 2378: Entity whose @Id is converted by an auto-apply AttributeConverter
package org.eclipse.persistence.jpa.converter.model.pk;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;

@Entity
public class ConvertEntityObjectPk {
    @Id
    @Column(columnDefinition = "INTEGER")
    private PkType type;

    private String name;

    public ConvertEntityObjectPk() {

    }

    public ConvertEntityObjectPk(PkType type, String name) {
        this.type = type;
        this.name = name;
    }

    public PkType getType() {
        return type;
    }

    public void setType(PkType type) {
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
