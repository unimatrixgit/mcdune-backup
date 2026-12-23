# Staging build retention

This bounds only `/mnt/HC_Volume_107481500/dunegit/ci/deploy-user/ci-deploy/artifacts`.
It does not operate on Git repositories, databases, uploads, backups or swap.
Default execution and `--dry-run` report JSON without deleting anything.
`--apply` is a separate explicit operation. Nothing in the website build installs
or enables this retention automatically.

## Policy

- Keep the six newest completed builds, plus active production, rollback,
  pending/built commits, retained releases and their transitive staging dependencies.
- Inspect process working directories, executables, open descriptors, mappings
  and absolute argv references. Unreadable process/release/state information
  retains everything and reports the uncertainty.
- Future builds write a completion timestamp only after install/build/tests pass.
  Legacy SHA directories are recognised from the existing builder's atomic final
  rename contract and its four required release files; their directory timestamp
  is the legacy completion-order approximation. Unknown or partial directories stay.
- An abandoned `.SHA.tmp.PID` directory additionally needs age >=24 hours,
  an absent PID and a complete process/dependency inventory.
- Never descend into nested mounts. Root aliases, top-level symlinks and unknown
  names cannot become deletion targets. Deletion uses a no-follow root descriptor
  and Python's symlink-attack-resistant rmtree. Revalidate identity, publication
  state and processes before each removal.
- Reclaim estimates use allocated blocks; multiply-linked files are excluded.
  They are conservative estimates, not a promise of the final filesystem delta.

## Integration — review before installation

Use the existing hourly `dunerealms-prune-web-releases.service` and its timer;
install `dunerealms-staging-retention.conf` as that service's drop-in only after
the initial dry-run is accepted. It runs after release retention, outside CI.
Do not put it in the build workflow or promoter's ExecStartPost.

All actors use the existing promotion `safe-lock`. Before enabling cleanup,
install both writer updates and the build service retry drop-in together:

| Repository file | Installed target |
| --- | --- |
| `prune-staging-builds.py` | `/usr/local/sbin/dunerealms-prune-staging-builds` |
| `dunerealms-build-release` | `/usr/local/bin/dunerealms-build-release` |
| `dunerealms-ci-trigger` | `/usr/local/bin/dunerealms-ci-trigger` |
| `dunerealms-staging-build-lock.conf` | `/etc/systemd/system/dunerealms-ci-build.service.d/staging-lock.conf` |
| `dunerealms-staging-retention.conf` | `/etc/systemd/system/dunerealms-prune-web-releases.service.d/staging.conf` |

Builder/request registration take a shared publication lock; cleanup and
promotion take the exclusive lock. Cleanup never waits for a busy mutex.
Expensive inventory runs outside the mutex, and cleanup leases it for only one
directory deletion at a time. The builder uses nonblocking acquisition and exit
75 for a temporary collision; systemd retries only 75, without waiting inside
the build or rerunning cleanup. Ordinary build errors are not retried by this
drop-in. Request registration locks only its atomic pending-commit write.

Preflight: ensure `dunedeploy` can traverse the lock's parent path and read the
existing lock file, without granting it general access to promotion state.
Never replace the lock inode while any actor can use it. Verify this and the
retry configuration before enabling the retention hook; do not install only
the cleaner while leaving the old uncoordinated builder running.

The reviewed deployed baselines on 19 November 2026 were:

```
5059e3fb5e7ca0ef3744642c32247d7c7f8ee0eca8d4386ad83b2f48930be4de  /usr/local/bin/dunerealms-build-release
a5231da5f442bd7950ae36cc5cdf895081c6e8a38a8ea4e2d0f4c406e62cfa89  /usr/local/bin/dunerealms-ci-trigger
599c8dbf07a14651a19b50c26e44f23df1b662e2cba4386f00e4743883c9fd67  /usr/local/sbin/dunerealms-promote-safe-v3
```

If these differ, review and merge newer server changes instead of overwriting
them. The existing promoter is not replaced by this patch. Reload systemd only
after installing the complete reviewed set; do not restart a running build or
publication to install it.

## Verification

`python3 -m unittest discover -s website/ops -p 'test_*.py'` exercises temporary
Linux fixtures, including real candidate removal, older protected versions,
transitive dependencies, stale/live temporary builds, pending state changes,
unreadable inventories, nested mounts and a separate concurrent publisher.
These are simulations; a production dry-run is separately required. Initial
production deletion remains outside this change and requires explicit approval.
