//! Faces made of ordinary signs, as people typed them before there were emoji.

/// Classic, happy, love, hugs, greetings, tea, cool, strong, dancing, animals, surprised,
/// who knows, tables, angry, sad.
pub const GROUPS: usize = 15;

/// The faces of one group, counted from 0, in the order they are shown.
pub fn group(g: usize) -> impl Iterator<Item = &'static str> {
    include_str!("../../../data/faces.txt")
        .split("# ")
        .skip(1)
        .nth(g)
        .unwrap_or("")
        .lines()
        .skip(1)
        .filter(|l| !l.is_empty())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::collections::HashSet;

    #[test]
    fn every_group_has_its_own_faces() {
        assert_eq!(group(0).next(), Some(":-)"));
        assert_eq!(group(11).next(), Some("¯\\_(ツ)_/¯"));
        assert_eq!(group(GROUPS).count(), 0);
        let mut seen = HashSet::new();
        for g in 0..GROUPS {
            assert!(group(g).count() >= 8, "group {g}");
            for face in group(g) {
                assert!(seen.insert(face), "{face} is there twice");
                assert_eq!(face, face.trim());
                assert!(face.chars().count() <= 20, "{face} is too long");
            }
        }
    }
}
