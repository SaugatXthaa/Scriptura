# diag2 branch — iOS compile diagnostics

Created from main @ 130659b (probe A tree).

Goal: capture the Kotlin/Native frontend failure that kills the iOS build
in ~2 minutes (last green iOS build was 40 min, two hours earlier).

NEXT: .github/workflows/compile-diag.yml runs the failing task
(linkReleaseFrameworkIosArm64 with the Build job's exact flags) and commits
the 300 KB gradle log tail to ios-diag/kn-framework.log on this branch.

This file may be deleted after diagnosis.
