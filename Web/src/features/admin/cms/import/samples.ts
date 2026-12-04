// Ví dụ dán nhanh (question-editor-spec 5.2); tiêu đề dạng là nhãn chuẩn lấy từ danh mục dạng câu.
import { labelOf } from '../../../exercises/questionTypes'

export const PASTE_SAMPLE = `# ${labelOf('CONNECTIVE_MCQ')}
Q: She was tired ___ she kept working.
A) because
*B) although
C) so
Giải thích: "although" diễn tả sự tương phản.

# ${labelOf('CONNECTIVE_CLOZE')}
Q: He stayed home {1} it rained. {2} he was ill, he went out.
1: because | since
2: Although | Though

# ${labelOf('CONNECTIVE_MATCH')}
Q: Nối hai vế
cause -> effect
although -> contrast

# ${labelOf('GRAMMAR_BUILD')}
Q: She / has / lived / here / since / 2010
`
