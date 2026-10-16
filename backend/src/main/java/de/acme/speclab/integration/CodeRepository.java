package de.acme.speclab.integration;

import java.util.List;

public interface CodeRepository {
    MergeRequestRef openMergeRequest(String changeName, String title, List<RepoFile> files);
    void merge(int iid);
    List<String> listBranches();
}
