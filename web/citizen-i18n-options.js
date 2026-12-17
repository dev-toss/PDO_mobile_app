// Dynamic citizen dropdown translations. Database values remain unchanged.
Object.assign(citizenKannada, {
  "Rural Drinking Water": "\u0c97\u0ccd\u0cb0\u0cbe\u0cae\u0cc0\u0ca3 \u0c95\u0cc1\u0ca1\u0cbf\u0caf\u0cc1\u0cb5 \u0ca8\u0cc0\u0cb0\u0cc1",
  "V-B Gram (NAREGA)": "\u0cb5\u0cbf-\u0cac\u0cbf \u0c97\u0ccd\u0cb0\u0cbe\u0cae (\u0ca8\u0cb0\u0cc7\u0c97\u0cbe)",
  "E - Swattu": "\u0c87 - \u0cb8\u0ccd\u0cb5\u0ca4\u0ccd\u0ca4\u0cc1",
  "Rural Sanitation": "\u0c97\u0ccd\u0cb0\u0cbe\u0cae\u0cc0\u0ca3 \u0ca8\u0cc8\u0cb0\u0ccd\u0cae\u0cb2\u0ccd\u0caf",
  "Others": "\u0c87\u0ca4\u0cb0\u0cc6",
  "Maximum 300 words.": "\u0c97\u0cb0\u0cbf\u0cae \u0cae\u0cbe\u0ca4\u0cc1\u0c97\u0cb3\u0cc1 300 \u0cae\u0cbe\u0ca4\u0ccd\u0cb0.",
  "Complaint description must not exceed 300 words.": "\u0ca6\u0cc2\u0cb0\u0cbf\u0ca8 \u0cb5\u0cbf\u0cb5\u0cb0\u0ca3\u0cc6\u0caf\u0cc1 300 \u0cae\u0cbe\u0ca4\u0cc1\u0c97\u0cb3\u0ca8\u0ccd\u0ca8\u0cc1 \u0cae\u0cc0\u0cb0\u0cac\u0cbe\u0cb0\u0ca6\u0cc1."
  ,"Your complaint is sent directly to the mapped PDO for your Taluka and Gram Panchayat. The EO and CEO receive it for oversight. You can track it in My complaints.": "\u0ca8\u0cbf\u0cae\u0ccd\u0cae \u0ca6\u0cc2\u0cb0\u0cc1\u0caf\u0ca8\u0ccd\u0ca8\u0cc1 \u0ca8\u0cbf\u0cae\u0ccd\u0cae \u0ca4\u0cbe\u0cb2\u0cc2\u0c95\u0cc1 \u0cae\u0ca4\u0ccd\u0ca4\u0cc1 \u0c97\u0ccd\u0cb0\u0cbe\u0cae \u0caa\u0c82\u0c9a\u0cbe\u0caf\u0ca4\u0cbf\u0caf \u0ca8\u0cbf\u0caf\u0cbf\u0ca4 \u0caa\u0cbf\u0ca1\u0cbf\u0c92\u0c97\u0cc6 \u0ca8\u0cc7\u0cb0\u0cb5\u0cbe\u0c97\u0cbf \u0c95\u0cb3\u0cc1\u0cb9\u0cbf\u0cb8\u0cb2\u0cbe\u0c97\u0cc1\u0ca4\u0ccd\u0ca4\u0ca6\u0cc6. \u0c88\u0c92 \u0cae\u0ca4\u0ccd\u0ca4\u0cc1 \u0cb8\u0cbf\u0c87\u0c92 \u0cae\u0cc7\u0cb2\u0ccd\u0cb5\u0cbf\u0c9a\u0cbe\u0cb0\u0ca3\u0cc6\u0c97\u0cbe\u0c97\u0cbf \u0cb8\u0ccd\u0cb5\u0cc0\u0c95\u0cb0\u0cbf\u0cb8\u0cc1\u0ca4\u0ccd\u0ca4\u0cb5\u0cc6. \u0ca8\u0ca8\u0ccd\u0ca8 \u0ca6\u0cc2\u0cb0\u0cc1\u0c97\u0cb3\u0cb2\u0ccd\u0cb2\u0cbf \u0cb8\u0ccd\u0ca5\u0cbf\u0ca4\u0cbf\u0caf\u0ca8\u0ccd\u0ca8\u0cc1 \u0cb5\u0cc0\u0c95\u0ccd\u0cb7\u0cbf\u0cb8\u0cac\u0cb9\u0cc1\u0ca6\u0cc1."
});

// Location names are stored in Kannada in the existing CRM tables. Use a
// deterministic Latin transliteration for English mode; never change the
// value submitted back to the server.
const citizenKannadaConsonants = {
  "\u0c95": "k", "\u0c96": "kh", "\u0c97": "g", "\u0c98": "gh", "\u0c99": "ng",
  "\u0c9a": "ch", "\u0c9b": "chh", "\u0c9c": "j", "\u0c9d": "jh", "\u0c9e": "ny",
  "\u0c9f": "t", "\u0ca0": "th", "\u0ca1": "d", "\u0ca2": "dh", "\u0ca3": "n",
  "\u0ca4": "t", "\u0ca5": "th", "\u0ca6": "d", "\u0ca7": "dh", "\u0ca8": "n",
  "\u0caa": "p", "\u0cab": "ph", "\u0cac": "b", "\u0cad": "bh", "\u0cae": "m",
  "\u0caf": "y", "\u0cb0": "r", "\u0cb2": "l", "\u0cb5": "v", "\u0cb6": "sh",
  "\u0cb7": "sh", "\u0cb8": "s", "\u0cb9": "h", "\u0cb3": "l"
};
const citizenKannadaVowels = {
  "\u0cbe": "aa", "\u0cbf": "i", "\u0cc0": "ee", "\u0cc1": "u", "\u0cc2": "oo",
  "\u0cc6": "e", "\u0cc7": "ee", "\u0cca": "o", "\u0ccb": "oo"
};
const citizenKannadaIndependentVowels = {
  "\u0c85": "a", "\u0c86": "aa", "\u0c87": "i", "\u0c88": "ee", "\u0c89": "u",
  "\u0c8a": "oo", "\u0c8b": "ru", "\u0c8e": "e", "\u0c8f": "ee",
  "\u0c90": "ai", "\u0c92": "o", "\u0c93": "oo", "\u0c94": "au"
};
const citizenKannadaMarks = {
  "\u0c82": "n", "\u0c83": "h", "\u0cc2": "oo", "\u0cc3": "ru", "\u0ccc": "au"
};

function citizenTransliterate(value) {
  let output = '';
  let consonant = false;
  for (const character of String(value || '')) {
    if (citizenKannadaConsonants[character]) {
      if (consonant) output += 'a';
      output += citizenKannadaConsonants[character];
      consonant = true;
    } else if (citizenKannadaVowels[character]) {
      output += citizenKannadaVowels[character];
      consonant = false;
    } else if (character === '\u0ccd') {
      consonant = false;
    } else if (citizenKannadaMarks[character]) {
      output += citizenKannadaMarks[character];
      consonant = false;
    } else if (citizenKannadaIndependentVowels[character]) {
      if (consonant) output += 'a';
      output += citizenKannadaIndependentVowels[character];
      consonant = false;
    } else if (character === '\ufffd' || (character >= '\u0c80' && character <= '\u0cff')) {
      // Ignore unsupported Kannada combining signs rather than leaking a
      // Kannada glyph or a replacement character into English mode.
      consonant = false;
    } else {
      if (consonant) output += 'a';
      output += character;
      consonant = false;
    }
  }
  if (consonant) output += 'a';
  return output.replace(/\s+/g, ' ').trim();
}

function citizenOptionLabel(value) {
  return citizenLanguage === 'kn' ? value : citizenTransliterate(value);
}
