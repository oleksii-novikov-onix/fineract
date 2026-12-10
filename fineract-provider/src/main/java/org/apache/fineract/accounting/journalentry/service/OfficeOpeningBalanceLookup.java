/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.accounting.journalentry.service;

import static org.apache.fineract.query.QAccGlJournalEntry.accGlJournalEntry;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.Param;
import com.querydsl.sql.SQLExpressions;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.journalentry.domain.OfficeOpeningBalance;
import org.apache.fineract.accounting.journalentry.domain.OfficeOpeningBalanceProjection;
import org.apache.fineract.query.QAccGlJournalEntry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OfficeOpeningBalanceLookup {

    private final SQLQueryFactory queryFactory;

    @Transactional(readOnly = true)
    public LocalDate findCutoff(final Long officeId) {
        final QAccGlJournalEntry je = new QAccGlJournalEntry("je");
        final Date entityDate = queryFactory.select(je.entryDate.min()).from(je)
                .where(je.isRunningBalanceCalculated.isFalse(), je.officeId.eq(officeId)).fetchOne();
        return entityDate == null ? null : entityDate.toLocalDate();
    }

    @Transactional(readOnly = true)
    public List<OfficeOpeningBalance> find(final Long officeId, final LocalDate cutoff) {
        return openingBalancesQuery(officeId, cutoff).fetch();
    }

    SQLQuery<OfficeOpeningBalance> openingBalancesQuery(final Long officeId, final LocalDate cutoff) {
        final QAccGlJournalEntry dailyEntry = new QAccGlJournalEntry("dailyEntry");
        final QAccGlJournalEntry accountEntry = new QAccGlJournalEntry("accountEntry");
        final Param<Date> before = new Param<>(Date.class, "cutoff");

        final SQLQuery<Long> latestIdPerAccountAndDay = SQLExpressions.select(dailyEntry.id.max()).from(dailyEntry)
                .where(dailyEntry.officeId.eq(officeId), dailyEntry.entryDate.lt(before))
                .groupBy(dailyEntry.accountId, dailyEntry.entryDate);
        final SQLQuery<Tuple> latestDayPerAccount = SQLExpressions.select(accountEntry.accountId, accountEntry.entryDate.max())
                .from(accountEntry).where(accountEntry.officeId.eq(officeId), accountEntry.entryDate.lt(before))
                .groupBy(accountEntry.accountId);

        return queryFactory.select(new OfficeOpeningBalanceProjection()).from(accGlJournalEntry)
                .where(accGlJournalEntry.id.in(latestIdPerAccountAndDay),
                        Expressions.list(accGlJournalEntry.accountId, accGlJournalEntry.entryDate).in(latestDayPerAccount))
                .set(before, cutoff == null ? null : Date.valueOf(cutoff));
    }
}
