package com.example.smartmall.search.domain;

import java.util.List;

/** Bounded kNN over the published alias, with all supported hard constraints applied before top-k. */
public interface GuideVectorCandidateStore {
    List<ProductSearchHit> search(ProductSearchIndexContract contract, GuideCandidateCriteria criteria,
            List<Double> vector);
}
