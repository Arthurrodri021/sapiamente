/** @type {import('tailwindcss').Config} */
module.exports = {
  content: [
    './src/**/*.{html,ts,scss}',
  ],
  theme: {
    extend: {
      colors: {
        topbar:  { dark: '#00525C', mid: '#006D73', light: '#008184' },
        teal:    { DEFAULT: '#087B7D', light: '#15908A', dark: '#055B62' },
        green:   { active: '#39C66B', soft: '#62C96C', title: '#00A783' },
        panel:   '#DCEDEA',
        card:    '#EAF7F6',
        border:  '#D7E3E1',
        gold:    { DEFAULT: '#D39A3A', light: '#F2B544' },
        bronze:  '#A96A35',
        silver:  '#A8A8A8',
        gray:    { icon: '#8E948C', toggle: '#7F847D', text: '#2B2B2B' },
        danger:  '#F87171',
        purple:  '#8B5CF6',
      },
      fontFamily: {
        sans: ['Roboto', 'Inter', 'sans-serif'],
      },
    },
  },
  plugins: [],
};
