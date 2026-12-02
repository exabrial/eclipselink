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
//       - 2378: Converter whose database type is Object. It writes a Long, the driver reads back an Integer.
package org.eclipse.persistence.jpa.converter.converters;

import javax.persistence.AttributeConverter;
import javax.persistence.Converter;

import org.eclipse.persistence.jpa.converter.model.pk.PkType;

@Converter(autoApply = true)
public class PkTypeToObjectConverter implements AttributeConverter<PkType, Object> {

    @Override
    public Object convertToDatabaseColumn(PkType attribute) {
        return attribute == null ? null : Long.valueOf(attribute.getCode());
    }

    @Override
    public PkType convertToEntityAttribute(Object dbData) {
        return dbData == null ? null : PkType.fromCode(((Number) dbData).intValue());
    }
}
