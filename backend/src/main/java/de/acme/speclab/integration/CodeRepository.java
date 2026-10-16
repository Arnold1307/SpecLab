package de.acme.speclab.integration;

import java.util.List;
import java.util.Map;

public interface CodeRepository {
    MergeRequestRef openMergeRequest(String changeName, String title, List<RepoFile> files);
    void merge(int iid);
    List<String> listBranches();
    Map<String, String> searchCodebase(String query);
}
