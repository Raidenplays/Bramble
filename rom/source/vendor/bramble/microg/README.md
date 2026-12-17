# microG

[microG](https://microg.org) (Apache 2.0) answers for Google's services, so apps from Bramble World that expect them work: notifications, sign-in, location and maps.

- `build.sh` gets both apps from microG's server and checks them. They keep microG's signature, because LineageOS only lets apps signed by microG stand in for Google's.
- `microg.xml` is how it starts out: notifications on, which registers the phone with Google. The Play Integrity parts are left off.
- `privapp-microg.xml` has to list every privileged permission a new version asks for, or Android won't start.
- To update: change the versions and checksums in `rom/source/config.sh`.
