/*
 * Copyright (c) Haulmont 2026. All Rights Reserved.
 * Use is subject to license terms.
 */

package io.flowset.control.export;

import io.flowset.control.datatype.EngineDateTime;
import io.flowset.control.security.UserTimeZoneResolver;
import io.jmix.core.DateTimeTransformations;
import io.jmix.core.metamodel.model.MetaPropertyPath;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.flowui.Notifications;
import io.jmix.gridexportflowui.GridExportProperties;
import io.jmix.gridexportflowui.exporter.entitiesloader.AllEntitiesLoaderFactory;
import io.jmix.gridexportflowui.exporter.excel.ExcelExporter;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

@Primary
@Component("control_ExcelExporter")
@Scope(BeanDefinition.SCOPE_PROTOTYPE)
public class ControlExcelExporter extends ExcelExporter {

    protected final UserTimeZoneResolver userTimeZoneResolver;

    public ControlExcelExporter(GridExportProperties gridExportProperties,
                                Notifications notifications, AllEntitiesLoaderFactory allEntitiesLoaderFactory,
                                CurrentAuthentication currentAuthentication,
                                DateTimeTransformations dateTimeTransformations,
                                UserTimeZoneResolver userTimeZoneResolver) {
        super(gridExportProperties, notifications, allEntitiesLoaderFactory, currentAuthentication, dateTimeTransformations);
        this.userTimeZoneResolver = userTimeZoneResolver;
    }

    /**
     * Exports a date of an engine as a date cell with the date as it is stored in the engine, by the clock of the
     * engine: an export is compared with the database and the logs of the engine. Unlike a data grid, the date
     * is not corrected by the difference between the clocks of the engine and Flowset Control.
     * <p>
     * The date is written in the time zone data grids show dates in.
     */
    @Override
    protected void formatValueCell(Cell cell, @Nullable Object cellValue, @Nullable MetaPropertyPath metaPropertyPath,
                                   int sizersIndex, int notificationRequired, int level,
                                   @Nullable Integer groupChildCount) {
        if (cellValue instanceof EngineDateTime engineDateTime) {
            cellValue = engineDateTime.toOffsetDateTime()
                    .atZoneSameInstant(userTimeZoneResolver.getTimeZone().toZoneId())
                    .toLocalDateTime();
        }
        super.formatValueCell(cell, cellValue, metaPropertyPath, sizersIndex, notificationRequired, level,
                groupChildCount);
    }

    @Override
    protected void createWorkbookWithSheet() {
        if (gridExportProperties.getExcel().isUseSxssf()) {
            // A shared strings table is required to keep the bold font of header cells: without it
            // SXSSF writes string cells as inline strings and drops rich text formatting runs.
            wb = new SXSSFWorkbook(null, SXSSFWorkbook.DEFAULT_WINDOW_SIZE, false, true);
        } else {
            wb = new XSSFWorkbook();
        }

        sheet = wb.createSheet("Export");
    }
}
