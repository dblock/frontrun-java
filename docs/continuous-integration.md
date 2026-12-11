# Continuous Integration

A fresh CI machine has no data, so every test runs. Keep the folder between runs to get ordering and selection there too. Run the full suite on your default branch, because Frontrun saves data only from a full passing run.

On GitHub Actions, cache the folder, keyed by branch, with a fallback to the default branch.

```yaml
- name: Cache Frontrun Data
  uses: actions/cache@v6
  with:
    path: target/frontrun
    key: frontrun-${{ github.ref_name }}-${{ github.sha }}
    restore-keys: |
      frontrun-${{ github.ref_name }}-
      frontrun-master-
```

Use `build/frontrun` with Gradle. Check out enough history for Git to find the commit of the last full run, with `fetch-depth: 0`. Frontrun fetches a missing commit from a shallow clone with `git fetch --depth=1 origin <sha>`, so a shallow clone also works.

Pull request runs then run the likely failures first. To run only the affected tests on a pull request, set `FRONTRUN_ONLY=affected` for that job, and keep a full run on the default branch.
