package m.co.rh.id.a_medic_log.app.provider;

import m.co.rh.id.a_medic_log.app.provider.command.DeleteMedicineCmd;
import m.co.rh.id.a_medic_log.app.provider.command.DeleteMedicineIntakeCmd;
import m.co.rh.id.a_medic_log.app.provider.command.DeleteMedicineReminderCmd;
import m.co.rh.id.a_medic_log.app.provider.command.DeleteNoteAttachmentCmd;
import m.co.rh.id.a_medic_log.app.provider.command.DeleteNoteAttachmentFileCmd;
import m.co.rh.id.a_medic_log.app.provider.command.DeleteNoteCmd;
import m.co.rh.id.a_medic_log.app.provider.command.DeleteNoteTagCmd;
import m.co.rh.id.a_medic_log.app.provider.command.DeleteProfileCmd;
import m.co.rh.id.a_medic_log.app.provider.command.ExportArchiveCmd;
import m.co.rh.id.a_medic_log.app.provider.command.ExportPdfReportCmd;
import m.co.rh.id.a_medic_log.app.provider.command.ExportSpreadsheetCmd;
import m.co.rh.id.a_medic_log.app.provider.command.GetAdherenceReportCmd;
import m.co.rh.id.a_medic_log.app.provider.command.GetTodayDoseStatusCmd;
import m.co.rh.id.a_medic_log.app.provider.command.ImportArchiveCmd;
import m.co.rh.id.a_medic_log.app.provider.command.LookupDrugCodeCmd;
import m.co.rh.id.a_medic_log.app.provider.command.NewMedicineCmd;
import m.co.rh.id.a_medic_log.app.provider.command.NewMedicineIntakeCmd;
import m.co.rh.id.a_medic_log.app.provider.command.NewMedicineReminderCmd;
import m.co.rh.id.a_medic_log.app.provider.command.NewNoteAttachmentCmd;
import m.co.rh.id.a_medic_log.app.provider.command.NewNoteAttachmentFileCmd;
import m.co.rh.id.a_medic_log.app.provider.command.NewNoteCmd;
import m.co.rh.id.a_medic_log.app.provider.command.NewNoteTagCmd;
import m.co.rh.id.a_medic_log.app.provider.command.NewProfileCmd;
import m.co.rh.id.a_medic_log.app.provider.command.PagedMedicineIntakeItemsCmd;
import m.co.rh.id.a_medic_log.app.provider.command.PagedMedicinesCmd;
import m.co.rh.id.a_medic_log.app.provider.command.PagedNoteItemsCmd;
import m.co.rh.id.a_medic_log.app.provider.command.PagedProfileItemsCmd;
import m.co.rh.id.a_medic_log.app.provider.command.QueryMedicineCmd;
import m.co.rh.id.a_medic_log.app.provider.command.QueryPrnMedicinesCmd;
import m.co.rh.id.a_medic_log.app.provider.command.UpdateMedicineCmd;
import m.co.rh.id.a_medic_log.app.provider.command.UpdateMedicineIntakeCmd;
import m.co.rh.id.a_medic_log.app.provider.command.UpdateMedicineReminderCmd;
import m.co.rh.id.a_medic_log.app.provider.command.UpdateNoteAttachmentCmd;
import m.co.rh.id.a_medic_log.app.provider.command.UpdateNoteCmd;
import m.co.rh.id.a_medic_log.app.provider.command.UpdateProfileCmd;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

public class CommandProviderModule implements ProviderModule {

    @Override
    public void provides(ProviderRegistry providerRegistry, Provider provider) {
        providerRegistry.registerLazy(NewProfileCmd.class, () -> new NewProfileCmd(provider));
        providerRegistry.registerLazy(UpdateProfileCmd.class, () -> new UpdateProfileCmd(provider));
        providerRegistry.registerLazy(DeleteProfileCmd.class, () -> new DeleteProfileCmd(provider));
        providerRegistry.registerLazy(PagedProfileItemsCmd.class, () -> new PagedProfileItemsCmd(provider));
        providerRegistry.registerLazy(DeleteNoteCmd.class, () -> new DeleteNoteCmd(provider));
        providerRegistry.registerLazy(PagedNoteItemsCmd.class, () -> new PagedNoteItemsCmd(provider));
        providerRegistry.registerLazy(NewNoteCmd.class, () -> new NewNoteCmd(provider));
        providerRegistry.registerLazy(UpdateNoteCmd.class, () -> new UpdateNoteCmd(provider));
        providerRegistry.registerLazy(NewNoteTagCmd.class, () -> new NewNoteTagCmd(provider));
        providerRegistry.registerLazy(DeleteNoteTagCmd.class, () -> new DeleteNoteTagCmd(provider));
        providerRegistry.registerLazy(NewMedicineCmd.class, () -> new NewMedicineCmd(provider));
        providerRegistry.registerLazy(UpdateMedicineCmd.class, () -> new UpdateMedicineCmd(provider));
        providerRegistry.registerLazy(DeleteMedicineCmd.class, () -> new DeleteMedicineCmd(provider));
        providerRegistry.registerLazy(QueryMedicineCmd.class, () -> new QueryMedicineCmd(provider));
        providerRegistry.registerLazy(QueryPrnMedicinesCmd.class, () -> new QueryPrnMedicinesCmd(provider));
        providerRegistry.registerLazy(NewMedicineReminderCmd.class, () -> new NewMedicineReminderCmd(provider));
        providerRegistry.registerLazy(UpdateMedicineReminderCmd.class, () -> new UpdateMedicineReminderCmd(provider));
        providerRegistry.registerLazy(DeleteMedicineReminderCmd.class, () -> new DeleteMedicineReminderCmd(provider));
        providerRegistry.registerLazy(NewMedicineIntakeCmd.class, () -> new NewMedicineIntakeCmd(provider));
        providerRegistry.registerLazy(UpdateMedicineIntakeCmd.class, () -> new UpdateMedicineIntakeCmd(provider));
        providerRegistry.registerLazy(DeleteMedicineIntakeCmd.class, () -> new DeleteMedicineIntakeCmd(provider));
        providerRegistry.registerLazy(PagedMedicineIntakeItemsCmd.class, () -> new PagedMedicineIntakeItemsCmd(provider));
        providerRegistry.registerLazy(PagedMedicinesCmd.class, () -> new PagedMedicinesCmd(provider));
        providerRegistry.registerLazy(GetAdherenceReportCmd.class, () -> new GetAdherenceReportCmd(provider));
        providerRegistry.registerLazy(GetTodayDoseStatusCmd.class, () -> new GetTodayDoseStatusCmd(provider));
        providerRegistry.registerLazy(NewNoteAttachmentCmd.class, () -> new NewNoteAttachmentCmd(provider));
        providerRegistry.registerLazy(UpdateNoteAttachmentCmd.class, () -> new UpdateNoteAttachmentCmd(provider));
        providerRegistry.registerLazy(DeleteNoteAttachmentCmd.class, () -> new DeleteNoteAttachmentCmd(provider));
        providerRegistry.registerLazy(NewNoteAttachmentFileCmd.class, () -> new NewNoteAttachmentFileCmd(provider));
        providerRegistry.registerLazy(DeleteNoteAttachmentFileCmd.class, () -> new DeleteNoteAttachmentFileCmd(provider));
        providerRegistry.registerLazy(ExportArchiveCmd.class, () -> new ExportArchiveCmd(provider));
        providerRegistry.registerLazy(ImportArchiveCmd.class, () -> new ImportArchiveCmd(provider));
        providerRegistry.registerLazy(ExportSpreadsheetCmd.class, () -> new ExportSpreadsheetCmd(provider));
        providerRegistry.registerLazy(ExportPdfReportCmd.class, () -> new ExportPdfReportCmd(provider));
        providerRegistry.registerLazy(LookupDrugCodeCmd.class, () -> new LookupDrugCodeCmd(provider));
    }
}
