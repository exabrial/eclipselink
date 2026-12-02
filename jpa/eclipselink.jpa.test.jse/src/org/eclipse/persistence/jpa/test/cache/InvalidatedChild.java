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
//     07/25/2025 - vladziv
//       - 2475: Original report, https://github.com/eclipse-ee4j/eclipselink/issues/2475
//     12/02/2026 - Jonathan S. Fisher
//       - 2475: Child that is invalidated in the shared cache
package org.eclipse.persistence.jpa.test.cache;

import javax.persistence.Entity;
import javax.persistence.Id;

@Entity
public class InvalidatedChild {
    @Id
    int id;

    String label;
}
