package com.example.smartmall.search.domain;

/** Repair authority is evaluated only for persisted repair jobs, never for full rebuilds or cleanup. */
public final class ProductRebuildAuthorization {
    private ProductRebuildAuthorization() { }
    public static boolean mayExecute(ProductRebuildRepository repository,ProductRebuildJob job,long actor) {
        return repository.mayManage(actor) || job.isRepair() && repository.mayRepair(actor);
    }
}
